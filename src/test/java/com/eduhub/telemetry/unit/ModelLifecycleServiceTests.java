package com.eduhub.telemetry.unit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.eduhub.telemetry.client.OllamaClient;
import com.eduhub.telemetry.service.ModelLifecycleService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ModelLifecycleServiceTests {
    private final OllamaClient ollamaClient = mock(OllamaClient.class);
    private final ModelLifecycleService service = new ModelLifecycleService(ollamaClient);

    @Test
    void keepsCurrentModelLoadedForConcurrentRequests() {
        assertTrue(service.beginStream("model-8b", () -> true));
        assertTrue(service.beginStream("model-8b", () -> true));

        service.endStream("model-8b");
        service.endStream("model-8b");

        verifyNoInteractions(ollamaClient);
    }

    @Test
    void cancelsWaitingRequestWithoutUnloadingCurrentModel() {
        assertTrue(service.beginStream("model-8b", () -> true));

        assertFalse(service.beginStream("model-9b", () -> false));

        service.endStream("model-8b");
        verifyNoInteractions(ollamaClient);
    }

    @Test
    void unloadsPreviousModelBeforeStartingDifferentModel() {
        assertTrue(service.beginStream("model-8b", () -> true));
        service.endStream("model-8b");

        assertTrue(service.beginStream("model-9b", () -> true));
        service.endStream("model-9b");

        verify(ollamaClient).unloadModel("model-8b");
    }

    @Test
    void waitsForActiveRequestsBeforeSwitchingModels() throws Exception {
        assertTrue(service.beginStream("model-8b", () -> true));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> switchRequest = executor.submit(() -> service.beginStream("model-9b", () -> true));

            Thread.sleep(150);
            assertFalse(switchRequest.isDone());
            verifyNoInteractions(ollamaClient);

            service.endStream("model-8b");
            assertTrue(switchRequest.get(2, TimeUnit.SECONDS));
            service.endStream("model-9b");
            verify(ollamaClient).unloadModel("model-8b");
        } finally {
            executor.shutdownNow();
        }
    }
}
