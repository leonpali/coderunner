package com.coderunner.config;

import com.coderunner.model.Language;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ConfigMapping(prefix = "coderunner")
public interface RunnerConfig {

    @WithDefault("kubernetes")
    String executor();

    /** Keyed by {@link Language#id()}. */
    Map<String, String> images();

    default String image(Language language) {
        String image = images().get(language.id());
        if (image == null || image.isBlank()) {
            throw new IllegalStateException("No runner image configured: set coderunner.images." + language.id());
        }
        return image;
    }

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

        @WithDefault("50")
        int maxQueued();

        @WithDefault("15m")
        Duration retention();
    }

    interface Security {
        /** Origins allowed to POST besides the one matching the Host header. */
        Optional<List<String>> allowedOrigins();
    }
}
