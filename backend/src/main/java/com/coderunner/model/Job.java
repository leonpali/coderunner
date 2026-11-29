package com.coderunner.model;

import java.time.Instant;

/** @param result null until the job is {@link JobState#FINISHED} */
public record Job(String id, JobState state, Instant submittedAt, Instant finishedAt, RunResult result) {

    public static Job queued(String id) {
        return new Job(id, JobState.QUEUED, Instant.now(), null, null);
    }

    public Job running() {
        return new Job(id, JobState.RUNNING, submittedAt, null, null);
    }

    public Job finished(RunResult result) {
        return new Job(id, JobState.FINISHED, submittedAt, Instant.now(), result);
    }
}
