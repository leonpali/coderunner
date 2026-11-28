package com.coderunner.model;

/**
 * @param stdout contains the compiler output on {@link RunStatus#COMPILE_ERROR}
 * @param stderr always empty for the Kubernetes executor, which returns both streams combined in stdout
 */
public record RunResult(
        RunStatus status,
        Integer exitCode,
        String stdout,
        String stderr,
        long durationMs) {
}
