package com.coderunner.executor;

import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.ConfigBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIf;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Requires the current kubeconfig context to reach a cluster where k8s/ is deployed
 * and coderunner/rust-runner is loaded into the nodes.
 */
@EnabledIf("sandboxNamespaceAvailable")
class KubernetesJobExecutorIT extends ExecutorContractIT {

    private static final String NAMESPACE = "coderunner-sandbox";

    private static KubernetesClient client;
    private static KubernetesJobExecutor executor;

    @BeforeAll
    static void connect() {
        client = new KubernetesClientBuilder().build();
        executor = new KubernetesJobExecutor(client, TestRunnerConfig.forExecutor("kubernetes"));
    }

    @AfterAll
    static void disconnect() {
        client.close();
    }

    @Override
    CodeExecutor executor() {
        return executor;
    }

    @AfterEach
    void leavesNoJobsOrConfigMapsBehind() {
        assertTrue(client.batch().v1().jobs().inNamespace(NAMESPACE)
                .withLabel("app", "coderunner-job").list().getItems().isEmpty(), "leftover Jobs");
        assertTrue(client.configMaps().inNamespace(NAMESPACE)
                .withLabel("app", "coderunner-job").list().getItems().isEmpty(), "leftover ConfigMaps");
    }

    static boolean sandboxNamespaceAvailable() {
        Config config = new ConfigBuilder(Config.autoConfigure(null))
                .withConnectionTimeout(3_000)
                .withRequestTimeout(3_000)
                .build();
        try (KubernetesClient probe = new KubernetesClientBuilder().withConfig(config).build()) {
            return probe.namespaces().withName(NAMESPACE).get() != null;
        } catch (Exception e) {
            return false;
        }
    }
}
