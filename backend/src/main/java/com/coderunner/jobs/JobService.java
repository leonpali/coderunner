package com.coderunner.jobs;

import com.coderunner.config.RunnerConfig;
import com.coderunner.executor.CodeExecutor;
import com.coderunner.model.Job;
import com.coderunner.model.JobState;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Jobs live in memory only, so with several replicas a client must keep talking to the same pod
 * (see sessionAffinity in k8s/base/backend.yaml).
 */
@ApplicationScoped
public class JobService {

    public record Submitted(Job job, CompletableFuture<RunResult> completion) {
    }

    private static final Logger LOG = Logger.getLogger(JobService.class);

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final CodeExecutor executor;
    private final RunnerConfig.Jobs config;
    private final ExecutorService workers;

    public JobService(CodeExecutor executor, RunnerConfig config) {
        this.executor = executor;
        this.config = config.jobs();
        this.workers = Executors.newFixedThreadPool(this.config.maxConcurrent());
    }

    /** @return empty if the queue is full */
    public synchronized Optional<Submitted> submit(RunRequest request) {
        evictExpired();
        long queued = jobs.values().stream().filter(j -> j.state() == JobState.QUEUED).count();
        if (queued >= config.maxQueued()) {
            return Optional.empty();
        }
        Job job = Job.queued(UUID.randomUUID().toString());
        jobs.put(job.id(), job);
        CompletableFuture<RunResult> completion = CompletableFuture.supplyAsync(() -> run(job.id(), request), workers);
        return Optional.of(new Submitted(job, completion));
    }

    public Optional<Job> find(String id) {
        return Optional.ofNullable(jobs.get(id));
    }

    private RunResult run(String id, RunRequest request) {
        jobs.computeIfPresent(id, (key, job) -> job.running());
        RunResult result;
        try {
            result = executor.execute(request);
        } catch (RuntimeException e) {
            LOG.errorf(e, "Job %s failed", id);
            result = new RunResult(RunStatus.INTERNAL_ERROR, null, "", "Internal error, see server logs", 0);
        }
        RunResult finalResult = result;
        jobs.computeIfPresent(id, (key, job) -> job.finished(finalResult));
        return result;
    }

    private void evictExpired() {
        Instant cutoff = Instant.now().minus(config.retention());
        jobs.values().removeIf(j -> j.finishedAt() != null && j.finishedAt().isBefore(cutoff));
    }

    @PreDestroy
    void shutdown() {
        workers.shutdownNow();
    }
}
