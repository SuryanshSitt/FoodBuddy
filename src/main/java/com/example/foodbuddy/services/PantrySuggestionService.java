package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.PantryRecipeDtos;
import com.example.foodbuddy.integrations.gemini.GeminiRecipeClient;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

@Service
public class PantrySuggestionService {
    private final PantrySuggestionStore store;
    private final GeminiRecipeClient gemini;
    private final Map<Long, Job> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16));

    public PantrySuggestionService(PantrySuggestionStore store, GeminiRecipeClient gemini) {
        this.store = store;
        this.gemini = gemini;
    }

    public PantryRecipeDtos.Result request(String email, boolean retry) {
        var snapshot = store.snapshot(email);
        if (snapshot.pantry().isEmpty()) return result("EMPTY", "Add usable groceries to get recipe suggestions.");
        var cached = store.cached(snapshot);
        if (cached.isPresent()) return new PantryRecipeDtos.Result("READY", null, cached.get());
        Job job = jobs.compute(snapshot.householdId(), (id, previous) -> {
            if (previous != null && ("GENERATING".equals(previous.status)
                    || (previous.fingerprint.equals(snapshot.fingerprint()) && "FAILED".equals(previous.status) && !retry)
                    || (previous.fingerprint.equals(snapshot.fingerprint()) && "FINISHED".equals(previous.status) && store.cached(snapshot).isPresent()))) {
                return previous;
            }
            Job next = new Job(snapshot.fingerprint());
            try {
                executor.execute(() -> {
                    try {
                        store.save(email, snapshot, gemini.suggest(snapshot.pantry()));
                        next.status = "FINISHED";
                    } catch (ResponseStatusException exception) {
                        next.message = exception.getReason();
                        next.status = "FAILED";
                    } catch (RuntimeException exception) {
                        next.message = "Unable to generate pantry recipes. Please retry.";
                        next.status = "FAILED";
                    }
                });
            } catch (RejectedExecutionException exception) {
                next.message = "Recipe generation is busy. Please retry.";
                next.status = "FAILED";
            }
            return next;
        });
        if ("FAILED".equals(job.status)) return result("FAILED", job.message);
        if ("FINISHED".equals(job.status)) {
            var finished = store.cached(snapshot);
            if (finished.isPresent()) return new PantryRecipeDtos.Result("READY", null, finished.get());
        }
        return result("GENERATING", "Finding recipes from your usable pantry stock…");
    }

    private PantryRecipeDtos.Result result(String status, String message) {
        return new PantryRecipeDtos.Result(status, message, List.of());
    }

    private static class Job {
        private final String fingerprint;
        private volatile String status = "GENERATING";
        private volatile String message;
        private Job(String fingerprint) { this.fingerprint = fingerprint; }
    }

    @PreDestroy
    public void stop() {
        executor.shutdownNow();
    }
}
