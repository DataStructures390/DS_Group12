package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group12.tvsearch.sources.VerifiedSeriesResolver;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AiConfigurationTest {
    @Test void ambiguityIsCheckedBeforeLiveResolution() {
        var resolver = mock(VerifiedSeriesResolver.class);
        when(resolver.isAmbiguous("[假資料] 同名劇")).thenReturn(true);
        when(resolver.resolve(anyString())).thenReturn(Optional.empty());
        var recognizer = new AiConfiguration().seriesRecognizer(resolver, true);
        assertEquals(SeriesRecognizer.Recognition.AMBIGUOUS, recognizer.recognize("[假資料] 同名劇"));
        assertEquals(SeriesRecognizer.Recognition.AMBIGUOUS,
            new AiConfiguration().seriesRecognizer(resolver, false).recognize("[假資料] 同名劇"));
        verify(resolver, never()).resolve(anyString());
    }
}
