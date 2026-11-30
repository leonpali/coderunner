package com.coderunner.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@ConfigMapping(prefix = "coderunner")
public interface RunnerConfig {

    /** "kubernetes" or "docker". */
    @WithDefault("kubernetes")
    String executor();

    @WithDefault("coderunner/rust-runner:latest")
    String image();

    @WithDefault("10s")
    Duration timeout();

    /** Separate from {@link #timeout()} because the first compile on a cold node can take several seconds. */
    @WithDefault("30s")
    Duration compileTimeout();

    @WithDefault("256Mi")
    String memoryLimit();

    @WithDefault("1")
    String cpuLimit();

    @WithDefault("65536")
    int maxOutputChars();

    Kubernetes kubernetes();

    Jobs jobs();

    Security security();

    interface Kubernetes {
        @WithDefault("coderunner-sandbox")
        String namespace();
    }

    interface Jobs {
        @WithDefault("4")
        int maxConcurrent();

        /** Submissions beyond this many waiting jobs are rejected with 503. */
        @WithDefault("50")
        int maxQueued();

        /** Finished jobs are kept in memory this long so clients can fetch the result. */
        @WithDefault("15m")
        Duration retention();
    }

    interface Security {
        /** Origins allowed to POST besides the one matching the Host header. */
        Optional<List<String>> allowedOrigins();
    }
}
