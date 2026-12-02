package com.coderunner.executor;

import io.fabric8.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIf;

/** See {@link KubernetesTestCluster} for what the cluster needs. */
@EnabledIf("com.coderunner.executor.KubernetesTestCluster#sandboxNamespaceAvailable")
class JavaKubernetesJobExecutorIT extends JavaExecutorContractIT {

    private static KubernetesClient client;
    private static KubernetesJobExecutor executor;

    @BeforeAll
    static void connect() {
        client = KubernetesTestCluster.connect();
        executor = KubernetesTestCluster.executor(client);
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
        KubernetesTestCluster.assertNoLeftovers(client);
    }
}
