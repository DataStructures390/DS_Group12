package com.group12.tvsearch.sources;

import com.group12.tvsearch.ai.CallBudget;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * search.web.provider selects the web search adapter:
 * tavily-live (default) searches Tavily; none returns nothing; brave-fixture returns offline fake data in Brave's format;
 * brave-live calls the Brave Web Search API with BRAVE_SEARCH_API_KEY from the environment.
 * A missing key does not stop startup: searches then report that web search is not connected.
 */
@Configuration
public class WebSearchConfiguration {
    public static final String FIXTURE_SOURCE = "BRAVE_FIXTURE";
    public static final String FIXTURE_NOTICE =
        "Brave 搜尋介面測試：以下全部是假資料，網址無法開啟，不是真實網頁。";
    public static final String LIVE_SOURCE = "BRAVE";
    public static final String LIVE_NOTICE =
        "Brave 網頁搜尋結果：已去重並依本專案公式排序；來源可信度仍需自行判斷。";

    public static final String TAVILY_FIXTURE_NOTICE =
        "Tavily 搜尋介面測試：以下全部是假資料，網址無法開啟，不是真實網頁。";
    public static final String TAVILY_NOTICE =
        "Tavily 網頁搜尋結果：已去重並依本專案四因素公式排序；未使用供應商的 answer 或 score。";

    @Bean(name = "webSearchClient")
    WebSearchClient configuredWebSearchClient(
            @Value("${search.web.provider:tavily-live}") String provider,
            @Value("${BRAVE_SEARCH_API_KEY:}") String braveKey,
            @Value("${search.web.brave.max-calls:30}") int maxCalls,
            @Value("${search.web.brave.timeout-seconds:5}") int timeoutSeconds,
            @Value("${TAVILY_API_KEY:}") String tavilyKey,
            @Value("${search.web.tavily.max-calls:30}") int tavilyMaxCalls,
            @Value("${search.web.tavily.timeout-seconds:5}") int tavilyTimeout,
            @Value("${search.web.tavily.include-domains:ptt.cc,dcard.tw}") List<String> domains,
            @Value("${search.web.tavily.include-raw-content:false}") boolean includeRawContent,
            @Value("${search.web.cache-seconds:300}") int cacheSeconds,
            @Value("${search.web.cache-capacity:256}") int capacity) {
        var client = webSearchClient(provider, braveKey, maxCalls, Duration.ofSeconds(timeoutSeconds),
            tavilyKey, tavilyMaxCalls, Duration.ofSeconds(tavilyTimeout), domains, includeRawContent);
        return client instanceof NoOpWebSearchClient ? client
            : new CachedWebSearchClient(client, Duration.ofSeconds(cacheSeconds), capacity, Clock.systemUTC());
    }

    /** Offline providers only; kept for tests and callers without live settings. */
    WebSearchClient webSearchClient(String provider) {
        return webSearchClient(provider, "", 0, Duration.ofSeconds(5));
    }

    WebSearchClient webSearchClient(String provider, String braveKey, int maxCalls, Duration timeout) {
        return webSearchClient(provider, braveKey, maxCalls, timeout, "", 0, timeout, List.of("ptt.cc", "dcard.tw"));
    }

    WebSearchClient webSearchClient(String provider, String braveKey, int maxCalls, Duration timeout,
            String tavilyKey, int tavilyMaxCalls, Duration tavilyTimeout, List<String> domains) {
        return webSearchClient(provider,braveKey,maxCalls,timeout,tavilyKey,tavilyMaxCalls,tavilyTimeout,domains,false);
    }
    WebSearchClient webSearchClient(String provider, String braveKey, int maxCalls, Duration timeout,
            String tavilyKey, int tavilyMaxCalls, Duration tavilyTimeout, List<String> domains, boolean includeRawContent) {
        return switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "tavily-fixture" -> {
                var transport = TavilyFixtureTransport.fromClasspath();
                yield new TavilyWebSearchClient(transport, new TavilyResultMapper(Clock.systemUTC(),includeRawContent),
                    "TAVILY_FIXTURE", TAVILY_FIXTURE_NOTICE, transport.sampleQueries());
            }
            case "tavily-live" -> {
                var transport = TavilyHttpTransport.create(tavilyKey, tavilyTimeout, new CallBudget(tavilyMaxCalls), domains,includeRawContent);
                yield new TavilyWebSearchClient(transport, new TavilyResultMapper(Clock.systemUTC(),includeRawContent),
                    "TAVILY", TAVILY_NOTICE, List.of(), () -> transport.configured()
                        ? "已連接 Tavily 網頁搜尋（本次啟動已用 " + transport.budget().used() + "／"
                            + transport.budget().limit() + " 次）。"
                        : "尚未設定 Tavily 金鑰（TAVILY_API_KEY），網頁搜尋未連接。");
            }
            case "none" -> new NoOpWebSearchClient();
            case "brave-fixture" -> {
                FixtureBraveTransport transport = FixtureBraveTransport.fromClasspath();
                yield new BraveWebSearchClient(transport, new BraveResultMapper(Clock.systemUTC()),
                    FIXTURE_SOURCE, FIXTURE_NOTICE, transport.sampleQueries());
            }
            case "brave-live" -> {
                BraveHttpTransport transport = BraveHttpTransport.create(braveKey, timeout, new CallBudget(maxCalls));
                yield new BraveWebSearchClient(transport, new BraveResultMapper(Clock.systemUTC()),
                    LIVE_SOURCE, LIVE_NOTICE, List.of(), () -> transport.configured()
                        ? "已連接 Brave 網頁搜尋（本次啟動已用 " + transport.budget().used() + "／"
                            + transport.budget().limit() + " 次）。"
                        : "尚未設定 Brave 金鑰（BRAVE_SEARCH_API_KEY），網頁搜尋未連接。");
            }
            default -> throw new IllegalStateException(
                "Unknown search.web.provider; use none, tavily-live, tavily-fixture, brave-live or brave-fixture");
        };
    }
}
