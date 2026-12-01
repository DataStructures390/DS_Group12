import com.group12.tvsearch.fallback.*;
import com.group12.tvsearch.model.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import static com.group12.tvsearch.fallback.FallbackTypes.*;

/** Offline acceptance demonstration. Every page and evidence pair below is synthetic. */
public class FallbackDemo {
    static List<SearchResult> pages(String name, int count, boolean animation) {
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> new SearchResult(
                "https://demo.example/" + name + i, "[假資料] 虛構作品" + (animation ? "（動畫）" : "（電視劇）"),
                "自寫測試文件，非真實影集資料。", "TEST_FIXTURE", ResultCategory.SERIES_INFORMATION,
                100, 100, 0, 0)).toList();
    }
    public static void main(String[] args) throws Exception {
        var output = new StringBuilder("# C 補救流程離線驗收\n\n"
                + "全部為自寫假資料／假證據；未呼叫 Tavily、Brave、TMDB 或 Gemini。\n"
                + "這是程式實際執行紀錄，不是人工品質評估或網站整合驗收。\n\n");
        for (String name : List.of("original", "alias", "actor", "ai", "none", "animation", "actor-ai", "error", "budget")) {
            Map<String, List<SearchResult>> fixtures = switch (name) {
                case "original" -> Map.of("q", pages(name, 3, false));
                case "alias", "ai", "actor-ai" -> Map.of("候選劇", pages(name, 3, false));
                case "actor" -> Map.of("劇一", pages("one", 1, false), "劇二", pages("two", 1, false),
                        "劇三", pages("three", 1, false));
                case "animation" -> Map.of("候選劇", pages(name, 3, true));
                default -> Map.of();
            };
            var ports = new FallbackPorts((q, limit) -> {
                if (name.equals("error")) throw new IllegalStateException("假服務錯誤");
                return fixtures.getOrDefault(q, List.of());
            }, q -> name.equals("alias") ? List.of("候選劇") : List.of(),
                    q -> name.equals("original") ? Recognition.RECOGNIZED : Recognition.UNRECOGNIZED,
                    q -> new ActorMatches(name.equals("actor") ? List.of(new ActorWork(1, "劇一"), new ActorWork(2, "劇二"),
                            new ActorWork(3, "劇三"), new ActorWork(4, "劇四")) : List.of(), false),
                    // Synthetic evidence pairs only; never a live verification implementation.
                    (q, row) -> fixtures.getOrDefault(q.query(), List.of()).contains(row),
                    (actor, title) -> Participation.UNCONFIRMED,
                    q -> List.of("ai", "actor-ai", "animation").contains(name) ? List.of("候選劇") : List.of());
            var policy = new FallbackPolicy(2, 2, name.equals("budget") ? 1 : 11,
                    100, 3, 45, Duration.ofSeconds(1), Duration.ofSeconds(10));
            var result = new FallbackEngine(policy, ports).search(new Request("q", null, name.equals("actor-ai"), 10));
            output.append("## ").append(name).append("\n\n")
                    .append("- 狀態：").append(result.status()).append("\n")
                    .append("- 正式結果：").append(result.results().size()).append("\n")
                    .append("- AI 候選：").append(result.aiCandidates().size()).append("\n")
                    .append("- 搜尋／AI／驗證次數：").append(result.searchCalls()).append(" / ")
                    .append(result.aiCalls()).append(" / ").append(result.verificationCalls()).append("\n")
                    .append("- 說明：").append(result.message()).append("\n");
            for (var candidate : result.aiCandidates()) output.append("- ").append(candidate.label()).append(" ")
                    .append(candidate.participation().label()).append("\n");
            for (var trace : result.trace()) output.append("- ").append(trace.stage()).append(": ")
                    .append(trace.message()).append("\n");
            output.append("\n");
        }
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/fallback-acceptance.md"), output);
    }
}
