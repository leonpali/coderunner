package com.coderunner.executor;

import com.coderunner.config.RunnerConfig;
import com.coderunner.model.Language;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;

@ApplicationScoped
public class ExecutorProducer {

    @Produces
    @ApplicationScoped
    CodeExecutor codeExecutor(RunnerConfig config,
                              Instance<KubernetesJobExecutor> kubernetes,
                              Instance<DockerExecutor> docker) {
        return switch (config.executor()) {
            case "kubernetes" -> kubernetes.get();
            case "docker" -> docker.get();
            default -> throw new IllegalStateException(
                    "Unknown coderunner.executor: " + config.executor() + " (expected kubernetes|docker)");
        };
    }

    void checkRunnerImages(@Observes StartupEvent event, RunnerConfig config) {
        for (Language language : Language.values()) {
            config.image(language);
        }
    }
}
