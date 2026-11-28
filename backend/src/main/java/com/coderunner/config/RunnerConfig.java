package com.coderunner.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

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

    interface Kubernetes {
        @WithDefault("coderunner-sandbox")
        String namespace();
    }
}
