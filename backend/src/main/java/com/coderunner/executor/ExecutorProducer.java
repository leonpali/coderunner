package com.coderunner.executor;

import com.coderunner.config.RunnerConfig;
import jakarta.enterprise.context.ApplicationScoped;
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
}
