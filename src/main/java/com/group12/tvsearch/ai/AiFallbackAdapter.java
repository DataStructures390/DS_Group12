package com.group12.tvsearch.ai;
import com.group12.tvsearch.service.AiFallbackService;
import java.util.List;
import java.util.function.*;
/** Preserve the safe failure reason and count only actually submitted Gemini requests. */
public final class AiFallbackAdapter implements AiFallbackService {
    private final AiSuggester ai;
    private final IntConsumer requested;
    private final Consumer<String> problem;
    public AiFallbackAdapter(AiSuggester ai, IntConsumer requested, Consumer<String> problem) {
        this.ai=ai; this.requested=requested; this.problem=problem;
    }
    /** The opt-in AI stage is best effort. Keep the safe provider notice without failing formal search. */
    List<String> optionalSuggestions(String q) {
        try {
            return suggestQueries(q);
        } catch (RuntimeException failed) {
            return List.of();
        }
    }
    public List<String> suggestQueries(String q) {
        if (!ai.enabled()) return List.of();
        var outcome=ai.suggest(q);
        if(outcome.requested()) requested.accept(1);
        if(outcome.problem()!=null) { problem.accept(outcome.problem()); throw new IllegalStateException("AI 服務無法使用。"); }
        return outcome.candidates();
    }
}
