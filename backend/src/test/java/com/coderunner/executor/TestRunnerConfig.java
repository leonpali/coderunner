package com.coderunner.executor;

import com.coderunner.config.RunnerConfig;

import java.time.Duration;
import java.util.Map;

record TestRunnerConfig(String executor, Duration timeout, Duration compileTimeout, int maxOutputChars)
        implements RunnerConfig {

    static final int MAX_OUTPUT_CHARS = 2_000;

    static TestRunnerConfig forExecutor(String executor) {
        // An OOM kill can take a few seconds near the limit; a tighter timeout makes it race the deadline.
        return new TestRunnerConfig(executor, Duration.ofSeconds(5), Duration.ofSeconds(60), MAX_OUTPUT_CHARS);
    }

    static final String RUST_IMAGE = "coderunner/rust-runner:latest";
    static final String C_IMAGE = "coderunner/c-runner:latest";
    static final String JAVA_IMAGE = "coderunner/java-runner:latest";

    @Override
    public Map<String, String> images() {
        return Map.of("rust", RUST_IMAGE, "c", C_IMAGE, "java", JAVA_IMAGE);
    }

    @Override
    public String memoryLimit() {
        return "256Mi";
    }

    @Override
    public String cpuLimit() {
        return "1";
    }

    @Override
    public Kubernetes kubernetes() {
        return () -> "coderunner-sandbox";
    }

    @Override
    public Jobs jobs() {
        throw new UnsupportedOperationException("executors don't use job settings");
    }

    @Override
    public Security security() {
        throw new UnsupportedOperationException("executors don't use security settings");
    }
}
