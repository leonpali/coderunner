package com.coderunner.executor;

import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.ConfigBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared by the Kubernetes executor ITs of every language. They require the current kubeconfig context to reach a
 * cluster where k8s/ is deployed and the runner images are loaded into the nodes.
 */
final class KubernetesTestCluster {

    static final String NAMESPACE = "coderunner-sandbox";

    private KubernetesTestCluster() {
    }

    static KubernetesClient connect() {
        return new KubernetesClientBuilder().build();
    }

    static KubernetesJobExecutor executor(KubernetesClient client) {
        return new KubernetesJobExecutor(client, TestRunnerConfig.forExecutor("kubernetes"));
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

    /** Counts every run in the namespace, so ITs touching the same cluster must not run concurrently. */
    static void assertNoLeftovers(KubernetesClient client) {
        assertTrue(client.batch().v1().jobs().inNamespace(NAMESPACE)
                .withLabel("app", "coderunner-job").list().getItems().isEmpty(), "leftover Jobs");
        assertTrue(client.configMaps().inNamespace(NAMESPACE)
                .withLabel("app", "coderunner-job").list().getItems().isEmpty(), "leftover ConfigMaps");
    }
}
