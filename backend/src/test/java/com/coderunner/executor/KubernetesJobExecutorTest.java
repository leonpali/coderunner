package com.coderunner.executor;

import com.coderunner.model.RunStatus;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodBuilder;
import io.fabric8.kubernetes.api.model.batch.v1.Job;
import io.fabric8.kubernetes.api.model.batch.v1.JobBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KubernetesJobExecutorTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 100, 101, 124, 137})
    void readsExitCodeOfTerminatedContainer(int code) {
        assertEquals(Optional.of(code), KubernetesJobExecutor.exitCode(terminatedPod(code)));
    }

    @Test
    void noExitCodeWhileContainerIsRunning() {
        Pod pod = new PodBuilder()
                .withNewStatus().addNewContainerStatus().withName("runner")
                    .withNewState().withNewRunning().endRunning().endState()
                .endContainerStatus().endStatus()
                .build();
        assertEquals(Optional.empty(), KubernetesJobExecutor.exitCode(pod));
    }

    @Test
    void noExitCodeWithoutPodStatus() {
        assertEquals(Optional.empty(), KubernetesJobExecutor.exitCode(new Pod()));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100, 101, 124, 137})
    void exitCodeTakesPrecedenceOverJobConditions(int code) {
        assertEquals(RunStatus.fromExitCode(code), KubernetesJobExecutor.resolveStatus(code, deadlineExceededJob()));
    }

    @Test
    void missingExitCodeAfterDeadlineIsTimeout() {
        assertEquals(RunStatus.TIMEOUT, KubernetesJobExecutor.resolveStatus(null, deadlineExceededJob()));
    }

    @Test
    void missingExitCodeWithoutDeadlineIsInternalError() {
        Job failed = new JobBuilder()
                .withNewStatus().withFailed(1)
                    .addNewCondition().withType("Failed").withStatus("True").withReason("BackoffLimitExceeded").endCondition()
                .endStatus()
                .build();
        assertEquals(RunStatus.INTERNAL_ERROR, KubernetesJobExecutor.resolveStatus(null, failed));
    }

    @Test
    void missingExitCodeAndJobIsInternalError() {
        assertEquals(RunStatus.INTERNAL_ERROR, KubernetesJobExecutor.resolveStatus(null, null));
    }

    private static Pod terminatedPod(int exitCode) {
        return new PodBuilder()
                .withNewStatus().addNewContainerStatus().withName("runner")
                    .withNewState().withNewTerminated().withExitCode(exitCode).endTerminated().endState()
                .endContainerStatus().endStatus()
                .build();
    }

    private static Job deadlineExceededJob() {
        return new JobBuilder()
                .withNewStatus().withFailed(1)
                    .addNewCondition().withType("Failed").withStatus("True").withReason("DeadlineExceeded").endCondition()
                .endStatus()
                .build();
    }
}
