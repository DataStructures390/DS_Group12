package com.group12.tvsearch.sources;

import com.group12.tvsearch.query.QueryProcessor;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * TMDB titles of the popular catalog, kept in their own tables of the same dedicated database.
 * They are never mixed with manually checked (VERIFIED) aliases, and they share the catalog's
 * six-month limit: fetching titles does not extend it.
 */
public final class PopularTranslationStore {
    public enum Source {
        TMDB_TRANSLATION("TMDB 翻譯"), TMDB_ALTERNATIVE("TMDB 其他名稱");
        private final String label;
        Source(String label) { this.label = label; }
        public String label() { return label; }
    }

    /** language is empty for alternative titles, because TMDB gives only their region; type is TMDB's label. */
    public record Title(long seriesId, Source source, String language, String region, String title,
                        String type, Instant fetchedAt) {}

    public record Progress(int total, int done, int failed) {}

    private final PopularCatalogStore catalog;
    private final Clock clock;
    private final QueryProcessor processor = new QueryProcessor();

    /** Adds the title tables to an existing catalog; its imported series are left as they are. */
    public PopularTranslationStore(PopularCatalogStore catalog, Clock clock) throws SQLException {
        this.catalog = catalog;
        this.clock = clock;
        try (var c = catalog.repository.open()) {
            c.setAutoCommit(false);
            try (var s = c.createStatement()) {
                s.execute("""
                    CREATE TABLE IF NOT EXISTS tmdb_title (
                      series_id INTEGER NOT NULL REFERENCES series(id) ON DELETE CASCADE,
                      source TEXT NOT NULL CHECK(source IN ('TMDB_TRANSLATION','TMDB_ALTERNATIVE')),
                      language TEXT NOT NULL, region TEXT NOT NULL, title TEXT NOT NULL,
                      normalized_title TEXT NOT NULL CHECK(length(normalized_title) > 0),
                      type TEXT NOT NULL, fetched_at TEXT NOT NULL,
                      PRIMARY KEY(series_id, source, language, region, normalized_title))""");
                s.execute("""
                    CREATE TABLE IF NOT EXISTS tmdb_title_progress (
                      series_id INTEGER PRIMARY KEY REFERENCES series(id) ON DELETE CASCADE,
                      status TEXT NOT NULL CHECK(status IN ('DONE','FAILED')),
                      reason TEXT NOT NULL, updated_at TEXT NOT NULL)""");
                c.commit();
            } catch (SQLException e) { c.rollback(); throw e; }
        }
    }

    void requireFresh() throws SQLException { catalog.requireFresh(); }
    void recordRequest() throws SQLException { catalog.recordRequest(); }

    /** Series without saved titles, in popularity order; earlier failures are offered again. */
    public List<Long> pending() throws SQLException {
        try (var c = catalog.repository.open(); var s = c.prepareStatement("""
                SELECT b.series_id FROM tmdb_basic b JOIN tmdb_candidate k ON k.id=b.series_id
                LEFT JOIN tmdb_title_progress p ON p.series_id=b.series_id
                WHERE p.status IS NULL OR p.status<>'DONE' ORDER BY k.ordinal"""); var rs = s.executeQuery()) {
            List<Long> ids = new ArrayList<>();
            while (rs.next()) ids.add(rs.getLong(1));
            return List.copyOf(ids);
        }
    }

    public Progress progress() throws SQLException {
        try (var c = catalog.repository.open(); var s = c.prepareStatement("""
                SELECT (SELECT COUNT(*) FROM tmdb_basic),
                  (SELECT COUNT(*) FROM tmdb_title_progress WHERE status='DONE'),
                  (SELECT COUNT(*) FROM tmdb_title_progress WHERE status='FAILED')"""); var rs = s.executeQuery()) {
            if (!rs.next()) throw new SQLException("Missing title import progress");
            return new Progress(rs.getInt(1), rs.getInt(2), rs.getInt(3));
        }
    }

    /**
     * Replaces one series' titles and marks it done in a single transaction. Blank and repeated
     * names are skipped; an alternative title that only repeats a translation adds nothing.
     */
    public void save(long seriesId, List<TmdbTranslation> translations, List<TmdbAlternativeTitle> alternatives)
            throws SQLException {
        String now = clock.instant().toString();
        try (var c = catalog.repository.open()) {
            c.setAutoCommit(false);
            try {
                try (var s = c.prepareStatement("DELETE FROM tmdb_title WHERE series_id=?")) {
                    s.setLong(1, seriesId); s.executeUpdate();
                }
                Set<String> translated = new HashSet<>();
                for (var t : translations) {
                    translated.add(processor.normalize(t.title()));
                    insert(c, seriesId, Source.TMDB_TRANSLATION, t.language(), t.region(), t.title(), "", now);
                }
                for (var a : alternatives) {
                    if (translated.contains(processor.normalize(a.title()))) continue;
                    insert(c, seriesId, Source.TMDB_ALTERNATIVE, "", a.region(), a.title(), a.type(), now);
                }
                mark(c, seriesId, "DONE", "", now);
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    public void fail(long seriesId, TmdbAccessException.Reason reason) throws SQLException {
        try (var c = catalog.repository.open()) {
            mark(c, seriesId, "FAILED", reason.name(), clock.instant().toString());
        }
    }

    private void insert(Connection c, long seriesId, Source source, String language, String region,
                        String title, String type, String now) throws SQLException {
        String normalized = processor.normalize(title);
        if (normalized.isBlank()) return;
        try (var s = c.prepareStatement("INSERT INTO tmdb_title VALUES(?,?,?,?,?,?,?,?) ON CONFLICT DO NOTHING")) {
            s.setLong(1, seriesId); s.setString(2, source.name()); s.setString(3, language); s.setString(4, region);
            s.setString(5, title.strip()); s.setString(6, normalized); s.setString(7, type); s.setString(8, now);
            s.executeUpdate();
        }
    }

    private static void mark(Connection c, long seriesId, String status, String reason, String now) throws SQLException {
        try (var s = c.prepareStatement("""
                INSERT INTO tmdb_title_progress VALUES(?,?,?,?) ON CONFLICT(series_id) DO UPDATE SET
                  status=excluded.status, reason=excluded.reason, updated_at=excluded.updated_at""")) {
            s.setLong(1, seriesId); s.setString(2, status); s.setString(3, reason); s.setString(4, now);
            s.executeUpdate();
        }
    }

    private static boolean imported(Connection c) throws SQLException {
        try (var s = c.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name='tmdb_title'");
             var rs = s.executeQuery()) {
            return rs.next();
        }
    }

    /** Read-only: series whose titles were fetched, even if TMDB had none for them. */
    public static Set<Long> importedIds(PopularCatalogStore catalog) throws SQLException {
        catalog.requireFresh();
        Set<Long> ids = new HashSet<>();
        try (var c = catalog.repository.open()) {
            if (!imported(c)) return Set.of();
            try (var s = c.prepareStatement("SELECT series_id FROM tmdb_title_progress WHERE status='DONE'");
                 var rs = s.executeQuery()) {
                while (rs.next()) ids.add(rs.getLong(1));
            }
        }
        return Set.copyOf(ids);
    }

    /** Read-only: a catalog whose titles were never imported simply has none. */
    public static List<Title> load(PopularCatalogStore catalog) throws SQLException {
        catalog.requireFresh();
        try (var c = catalog.repository.open()) {
            if (!imported(c)) return List.of();
            try (var s = c.prepareStatement("SELECT * FROM tmdb_title ORDER BY series_id,source,language,region,title");
                 var rs = s.executeQuery()) {
                List<Title> titles = new ArrayList<>();
                while (rs.next()) titles.add(new Title(rs.getLong("series_id"), Source.valueOf(rs.getString("source")),
                    rs.getString("language"), rs.getString("region"), rs.getString("title"),
                    rs.getString("type"), Instant.parse(rs.getString("fetched_at"))));
                return List.copyOf(titles);
            }
        }
    }
}
