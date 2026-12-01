import com.group12.tvsearch.fallback.ScopeFilter;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Generates offline examples for a human to review; no service or network is used. */
public class ScopeFilterReview {
    record Example(String title, String summary, ResultCategory category) {}

    public static void main(String[] args) throws Exception {
        var info = ResultCategory.SERIES_INFORMATION;
        var cases = List.of(
                new Example("Harbor Lights", "《Harbor Lights》是一部電影。", info),
                new Example("Harbor Lights（電視劇）", "本作是一部電影。", info),
                new Example("Harbor Lights", "本作不是電影。", info),
                new Example("Harbor Lights", "《另一部作品》是一部電影。本作是真人影集。", info),
                new Example("老白最後的選擇", "本劇是真人影集。", ResultCategory.COMMUNITY_DISCUSSION),
                new Example("Harbor Lights", "這篇影評比較電影與真人影集。", info),
                new Example("芒果的營養成分", "本文介紹水果的營養。", info),
                new Example("Harbor Lights", "This work is a film?", info));
        StringBuilder report = new StringBuilder("# C 過濾器人工檢查表\n\n"
                + "以下全部是自寫假資料，不是實際影集資料或搜尋服務回應。\n"
                + "判斷由目前的 ScopeFilter 實際執行產生；人工判斷尚未填寫。\n\n"
                + "KEEP＝有類型線索，仍需驗證相關性；EXCLUDE＝排除；REVIEW＝保留待確認。\n\n"
                + "請檢查是否誤刪討論文，以及證據不足時是否應維持待確認。\n\n");
        var filter = new ScopeFilter();
        for (int i = 0; i < cases.size(); i++) {
            var example = cases.get(i);
            var result = new SearchResult("https://review.example/" + (i + 1), "[假資料] " + example.title(),
                    example.summary(), "TEST_FIXTURE", example.category(), 0, 0, 0, 0);
            var decision = filter.evaluate(result);
            report.append("## 案例 ").append(i + 1).append("\n\n")
                    .append("- 標題：").append(result.title()).append("\n")
                    .append("- 摘要：").append(result.snippet()).append("\n")
                    .append("- 程式判斷：**").append(decision.action()).append("**\n")
                    .append("- 理由：").append(decision.reason().message()).append("\n")
                    .append("- 人工判斷：待填\n\n");
        }
        Path output = Path.of("target/scope-filter-review.md");
        Files.createDirectories(output.getParent());
        Files.writeString(output, report);
    }
}
