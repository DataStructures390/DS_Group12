package com.group12.tvsearch.sources;

import com.group12.tvsearch.model.*;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Dedicated, resumable API cache. Never adds rows to the immutable curated database. */
public final class PopularCatalogStore {
    final SqliteMetadataRepository repository;
    private final Clock clock;
    public record State(int target, int nextPage, int totalPages, int accepted, int examined,
                        int requests, Instant createdAt) {
        public Instant expiresAt() { return createdAt.atZone(ZoneOffset.UTC).plusMonths(6).toInstant(); }
    }

    public PopularCatalogStore(Path path, int target, boolean initialize, Clock clock) throws SQLException, IOException {
        if (target < 1 || target > 500) throw new IllegalArgumentException("Target must be 1..500");
        if (!initialize && !java.nio.file.Files.isRegularFile(path)) throw new IOException("Import the catalog first");
        this.clock = clock;
        repository = new SqliteMetadataRepository(path);
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                boolean managed;
                try (var s = c.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name='tmdb_import_state'");
                     var rs = s.executeQuery()) { managed = rs.next(); }
                if (!managed) {
                    if (!initialize || scalar(c, "SELECT COUNT(*) FROM series") != 0
                            || scalar(c, "SELECT COUNT(*) FROM document") != 0)
                        throw new SQLException("A dedicated empty catalog database is required");
                    try (var s = c.createStatement()) {
                        s.execute("CREATE TABLE tmdb_import_state (id INTEGER PRIMARY KEY CHECK(id=1), version INTEGER NOT NULL, target INTEGER NOT NULL, next_page INTEGER NOT NULL, total_pages INTEGER NOT NULL, requests INTEGER NOT NULL, created_at TEXT NOT NULL)");
                        s.execute("CREATE TABLE tmdb_candidate (id INTEGER PRIMARY KEY, ordinal INTEGER UNIQUE NOT NULL, status TEXT NOT NULL CHECK(status IN ('PENDING','ACCEPTED','REJECTED')))");
                        s.execute("CREATE TABLE tmdb_basic (series_id INTEGER PRIMARY KEY REFERENCES series(id), display_title TEXT NOT NULL, original_language TEXT NOT NULL, first_air_date TEXT NOT NULL, fetched_at TEXT NOT NULL)");
                    }
                    try (var s = c.prepareStatement("INSERT INTO tmdb_import_state VALUES(1,1,?,1,100,0,?)")) {
                        s.setInt(1, target); s.setString(2, clock.instant().toString()); s.executeUpdate();
                    }
                }
                try (var s = c.prepareStatement("SELECT version,target FROM tmdb_import_state WHERE id=1"); var rs = s.executeQuery()) {
                    if (!rs.next() || rs.getInt(1) != 1 || (initialize && rs.getInt(2) != target))
                        throw new SQLException("Unsupported catalog version or changed import target");
                }
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
        requireFresh();
    }

    private static int scalar(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement(); var rs = s.executeQuery(sql)) { return rs.next() ? rs.getInt(1) : 0; }
    }

    public State state() throws SQLException {
        try (var c = repository.open(); var s = c.prepareStatement("SELECT * FROM tmdb_import_state WHERE id=1"); var rs = s.executeQuery()) {
            if (!rs.next()) throw new SQLException("Missing import state");
            return new State(rs.getInt("target"), rs.getInt("next_page"), rs.getInt("total_pages"),
                scalar(c, "SELECT COUNT(*) FROM tmdb_candidate WHERE status='ACCEPTED'"),
                scalar(c, "SELECT COUNT(*) FROM tmdb_candidate WHERE status<>'PENDING'"),
                rs.getInt("requests"), Instant.parse(rs.getString("created_at")));
        }
    }

    public void requireFresh() throws SQLException {
        if (!clock.instant().isBefore(state().expiresAt()))
            throw new SQLException("Catalog cache expired; refresh into a new approved database before use");
    }

    public OptionalLong pending() throws SQLException {
        try (var c = repository.open(); var s = c.prepareStatement("SELECT id FROM tmdb_candidate WHERE status='PENDING' ORDER BY ordinal LIMIT 1"); var rs = s.executeQuery()) {
            return rs.next() ? OptionalLong.of(rs.getLong(1)) : OptionalLong.empty();
        }
    }

    public void recordRequest() throws SQLException {
        try (var c = repository.open(); var s = c.prepareStatement("UPDATE tmdb_import_state SET requests=requests+1 WHERE id=1")) { s.executeUpdate(); }
    }

    public void addPage(TmdbCatalogSource.Page page) throws SQLException {
        if (page.page() != state().nextPage() || page.page() > 100 || page.totalPages() < page.page() || page.ids().size() > 100)
            throw new IllegalArgumentException("Invalid popular page");
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                try (var s = c.prepareStatement("INSERT INTO tmdb_candidate VALUES(?,?,'PENDING') ON CONFLICT(id) DO NOTHING")) {
                    int position = (page.page() - 1) * 100;
                    for (long id : page.ids()) {
                        if (id <= 0) throw new IllegalArgumentException("Invalid TV ID");
                        s.setLong(1, id); s.setInt(2, ++position); s.executeUpdate();
                    }
                }
                try (var s = c.prepareStatement("UPDATE tmdb_import_state SET next_page=?,total_pages=? WHERE id=1")) {
                    s.setInt(1, page.page() + 1); s.setInt(2, Math.min(100, page.totalPages())); s.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    public void finish(long id, Optional<TmdbCatalogSource.Basic> basic) throws SQLException {
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                try (var s = c.prepareStatement("SELECT status FROM tmdb_candidate WHERE id=?")) {
                    s.setLong(1, id);
                    try (var rs = s.executeQuery()) {
                        if (!rs.next() || !"PENDING".equals(rs.getString(1))) throw new SQLException("Candidate is not pending");
                    }
                }
                if (basic.isPresent()) {
                    if (scalar(c, "SELECT COUNT(*) FROM tmdb_candidate WHERE status='ACCEPTED'") >= state().target())
                        throw new SQLException("Catalog target reached");
                    saveBasic(c, id, basic.get());
                }
                try (var s = c.prepareStatement("UPDATE tmdb_candidate SET status=? WHERE id=?")) {
                    s.setString(1, basic.isPresent() ? "ACCEPTED" : "REJECTED"); s.setLong(2, id); s.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    /** Identity checks, series, aliases, information result and basic fields, inside the caller's transaction. */
    private void saveBasic(Connection c, long id, TmdbCatalogSource.Basic b) throws SQLException {
        var series = b.series();
        if (series.id() != id || !("tmdb:tv:" + id).equals(series.externalId())
                || series.originalTitle() == null || series.originalTitle().isBlank()
                || series.originCountry() == null || !series.originCountry().matches("(?:[A-Z]{2}(?:,[A-Z]{2})*)?")
                || b.displayTitle() == null || b.displayTitle().isBlank()
                || b.originalLanguage() == null || !b.originalLanguage().matches("[a-z]{2,3}")
                || b.firstAirDate() == null)
            throw new IllegalArgumentException("Invalid basic TV identity");
        if (!b.firstAirDate().isEmpty()) LocalDate.parse(b.firstAirDate());
        String source = "https://www.themoviedb.org/tv/" + id;
        String evidence = "TMDB TV details; " + source + "; checked " + clock.instant();
        repository.saveSeries(c, series, true);
        repository.saveAlias(c, new SeriesAlias(id, b.originalLanguage(), series.originalTitle(), true), evidence);
        repository.saveAlias(c, new SeriesAlias(id, "en", b.displayTitle(), true), evidence);
        String note = "TMDB 影集基本資料快取；原名：" + series.originalTitle()
            + "；製作國家／地區：" + (series.originCountry().isBlank() ? "未提供" : series.originCountry())
            + "；首播日期：" + (b.firstAirDate().isBlank() ? "未提供" : b.firstAirDate())
            + "。非影評或即時網頁結果。";
        repository.saveDocument(c, new MetadataDocument("tmdb-tv-" + id, id, source, b.displayTitle(),
            note, ResultCategory.SERIES_INFORMATION, evidence,
            "TMDB API cache; account-approved use required; expire within six calendar months"));
        try (var s = c.prepareStatement("INSERT INTO tmdb_basic VALUES(?,?,?,?,?)")) {
            s.setLong(1, id); s.setString(2, b.displayTitle()); s.setString(3, b.originalLanguage());
            s.setString(4, b.firstAirDate()); s.setString(5, clock.instant().toString()); s.executeUpdate();
        }
    }

    // ---- Country lists (Issue #45): popular series of one production country, beside the global list ----

    /**
     * accepted: series newly imported for this country; listed: live-action series of this country that
     * were already in the catalog; rejected: failed the scope check here; skipped: already rejected
     * elsewhere. The target is the country's top series that pass the scope check, so listed ones count.
     */
    public record CountryState(String country, int target, int maxPages, int nextPage, int totalPages,
                               int accepted, int listed, int rejected, int skipped) {
        public boolean exhausted() { return nextPage > totalPages; }
        public int counted() { return accepted + listed; }
    }

    private static boolean table(Connection c, String name) throws SQLException {
        try (var s = c.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?")) {
            s.setString(1, name);
            try (var rs = s.executeQuery()) { return rs.next(); }
        }
    }

    private static void checkCountry(String country) {
        if (country == null || !country.matches("[A-Z]{2}")) throw new IllegalArgumentException("Country must look like KR");
    }

    /**
     * Adds the country tables on first use and records this country's target. The global list, its
     * progress and the six-month limit are unchanged. A target cannot change once recorded.
     */
    public void startCountry(String country, int target, int maxPages) throws SQLException {
        checkCountry(country);
        if (target < 1 || target > 500 || maxPages < 1 || maxPages > 500)
            throw new IllegalArgumentException("Country target and page limit must be 1..500");
        requireFresh();
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                try (var s = c.createStatement()) {
                    s.execute("CREATE TABLE IF NOT EXISTS tmdb_country_state (country TEXT PRIMARY KEY CHECK(length(country)=2), target INTEGER NOT NULL, max_pages INTEGER NOT NULL, next_page INTEGER NOT NULL, total_pages INTEGER NOT NULL)");
                    s.execute("CREATE TABLE IF NOT EXISTS tmdb_country_candidate (country TEXT NOT NULL REFERENCES tmdb_country_state(country), id INTEGER NOT NULL CHECK(id>0), ordinal INTEGER NOT NULL, status TEXT NOT NULL CHECK(status IN ('PENDING','ACCEPTED','LISTED','REJECTED','SKIPPED')), PRIMARY KEY(country,id), UNIQUE(country,ordinal))");
                }
                try (var s = c.prepareStatement("INSERT INTO tmdb_country_state VALUES(?,?,?,1,?) ON CONFLICT(country) DO NOTHING")) {
                    s.setString(1, country); s.setInt(2, target); s.setInt(3, maxPages); s.setInt(4, maxPages); s.executeUpdate();
                }
                try (var s = c.prepareStatement("SELECT target,max_pages FROM tmdb_country_state WHERE country=?")) {
                    s.setString(1, country);
                    try (var rs = s.executeQuery()) {
                        if (!rs.next() || rs.getInt(1) != target || rs.getInt(2) != maxPages)
                            throw new SQLException("Changed country target; use a new database to change it");
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    public CountryState countryState(String country) throws SQLException {
        checkCountry(country);
        try (var c = repository.open(); var s = c.prepareStatement("""
                SELECT st.target, st.max_pages, st.next_page, st.total_pages,
                  (SELECT COUNT(*) FROM tmdb_country_candidate k WHERE k.country=st.country AND k.status='ACCEPTED'),
                  (SELECT COUNT(*) FROM tmdb_country_candidate k WHERE k.country=st.country AND k.status='LISTED'),
                  (SELECT COUNT(*) FROM tmdb_country_candidate k WHERE k.country=st.country AND k.status='REJECTED'),
                  (SELECT COUNT(*) FROM tmdb_country_candidate k WHERE k.country=st.country AND k.status='SKIPPED')
                FROM tmdb_country_state st WHERE st.country=?""")) {
            s.setString(1, country);
            try (var rs = s.executeQuery()) {
                if (!rs.next()) throw new SQLException("Country not started");
                return new CountryState(country, rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4),
                    rs.getInt(5), rs.getInt(6), rs.getInt(7), rs.getInt(8));
            }
        }
    }

    public void addCountryPage(String country, TmdbCatalogSource.Page page) throws SQLException {
        var state = countryState(country);
        if (page.page() != state.nextPage() || page.totalPages() < 0 || page.ids().size() > 100)
            throw new IllegalArgumentException("Invalid country page");
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                try (var s = c.prepareStatement("INSERT INTO tmdb_country_candidate VALUES(?,?,?,'PENDING') ON CONFLICT DO NOTHING")) {
                    int position = (page.page() - 1) * 100;
                    for (long id : page.ids()) {
                        if (id <= 0) throw new IllegalArgumentException("Invalid TV ID");
                        s.setString(1, country); s.setLong(2, id); s.setInt(3, ++position); s.executeUpdate();
                    }
                }
                try (var s = c.prepareStatement("UPDATE tmdb_country_state SET next_page=?,total_pages=? WHERE country=?")) {
                    s.setInt(1, page.page() + 1); s.setInt(2, Math.min(state.maxPages(), page.totalPages()));
                    s.setString(3, country); s.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    /**
     * Next candidate that needs a request, in popularity order. On the way, series already in the
     * catalog are marked LISTED (they count toward the target) and series already rejected elsewhere
     * are marked SKIPPED (they do not); neither costs a request. Stops as soon as the target is met,
     * so a country never takes more than its top `target` live-action series.
     */
    public OptionalLong pendingCountry(String country) throws SQLException {
        int target = countryState(country).target();
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                while (true) {
                    int counted;
                    try (var s = c.prepareStatement("SELECT COUNT(*) FROM tmdb_country_candidate WHERE country=? AND status IN ('ACCEPTED','LISTED')")) {
                        s.setString(1, country);
                        try (var rs = s.executeQuery()) { rs.next(); counted = rs.getInt(1); }
                    }
                    if (counted >= target) { c.commit(); return OptionalLong.empty(); }
                    long id;
                    try (var s = c.prepareStatement("SELECT id FROM tmdb_country_candidate WHERE country=? AND status='PENDING' ORDER BY ordinal LIMIT 1")) {
                        s.setString(1, country);
                        try (var rs = s.executeQuery()) {
                            if (!rs.next()) { c.commit(); return OptionalLong.empty(); }
                            id = rs.getLong(1);
                        }
                    }
                    String known = knownStatus(c, country, id);
                    if (known == null) { c.commit(); return OptionalLong.of(id); }
                    try (var s = c.prepareStatement("UPDATE tmdb_country_candidate SET status=? WHERE country=? AND id=?")) {
                        s.setString(1, known); s.setString(2, country); s.setLong(3, id); s.executeUpdate();
                    }
                }
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    /** LISTED when already imported, SKIPPED when already rejected elsewhere, null when still unknown. */
    private static String knownStatus(Connection c, String country, long id) throws SQLException {
        try (var s = c.prepareStatement("""
                SELECT CASE WHEN EXISTS (SELECT 1 FROM tmdb_basic WHERE series_id=?) THEN 'LISTED'
                  WHEN EXISTS (SELECT 1 FROM tmdb_candidate WHERE id=? AND status='REJECTED')
                    OR EXISTS (SELECT 1 FROM tmdb_country_candidate WHERE id=? AND country<>? AND status='REJECTED') THEN 'SKIPPED'
                END""")) {
            s.setLong(1, id); s.setLong(2, id); s.setLong(3, id); s.setString(4, country);
            try (var rs = s.executeQuery()) { return rs.next() ? rs.getString(1) : null; }
        }
    }

    public void finishCountry(String country, long id, Optional<TmdbCatalogSource.Basic> basic) throws SQLException {
        var state = countryState(country);
        try (var c = repository.open()) {
            c.setAutoCommit(false);
            try {
                try (var s = c.prepareStatement("SELECT status FROM tmdb_country_candidate WHERE country=? AND id=?")) {
                    s.setString(1, country); s.setLong(2, id);
                    try (var rs = s.executeQuery()) {
                        if (!rs.next() || !"PENDING".equals(rs.getString(1))) throw new SQLException("Candidate is not pending");
                    }
                }
                if (basic.isPresent()) {
                    if (state.counted() >= state.target()) throw new SQLException("Country target reached");
                    saveBasic(c, id, basic.get());
                }
                try (var s = c.prepareStatement("UPDATE tmdb_country_candidate SET status=? WHERE country=? AND id=?")) {
                    s.setString(1, basic.isPresent() ? "ACCEPTED" : "REJECTED"); s.setString(2, country); s.setLong(3, id);
                    s.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    /** Series accepted from both the global list and the country lists. */
    public int acceptedTotal() throws SQLException {
        try (var c = repository.open()) {
            int countries = table(c, "tmdb_country_candidate")
                ? scalar(c, "SELECT COUNT(*) FROM tmdb_country_candidate WHERE status='ACCEPTED'") : 0;
            return state().accepted() + countries;
        }
    }

    /** segment: GLOBAL for the global popular list, otherwise the production country it was added for. */
    public record Entry(long id, String displayTitle, String originalLanguage, String segment) {
        public static final String GLOBAL = "GLOBAL";
    }

    /** Imported series: the global list most popular first, then each country list in the order it was added. */
    public List<Entry> entries() throws SQLException {
        requireFresh();
        try (var c = repository.open()) {
            String sql = "SELECT b.series_id, b.display_title, b.original_language, 'GLOBAL', 0, 0, k.ordinal "
                + "FROM tmdb_basic b JOIN tmdb_candidate k ON k.id=b.series_id";
            if (table(c, "tmdb_country_candidate"))
                sql += " UNION ALL SELECT b.series_id, b.display_title, b.original_language, k.country, 1, st.rowid, k.ordinal "
                    + "FROM tmdb_basic b JOIN tmdb_country_candidate k ON k.id=b.series_id AND k.status='ACCEPTED' "
                    + "JOIN tmdb_country_state st ON st.country=k.country";
            try (var s = c.prepareStatement(sql + " ORDER BY 5, 6, 7"); var rs = s.executeQuery()) {
                List<Entry> entries = new ArrayList<>();
                while (rs.next()) entries.add(new Entry(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)));
                return List.copyOf(entries);
            }
        }
    }

    public SqliteMetadataRepository.IndexSnapshot snapshot() throws SQLException {
        requireFresh();
        var snapshot = repository.loadIndexSnapshot();
        int accepted = acceptedTotal();
        if (snapshot.series().size() != accepted || snapshot.documents().size() != accepted)
            throw new SQLException("Catalog consistency check failed");
        return snapshot;
    }
}
