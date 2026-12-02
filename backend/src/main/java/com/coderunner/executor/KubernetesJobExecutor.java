package com.coderunner.executor;

import com.coderunner.config.RunnerConfig;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.api.model.ContainerStateTerminated;
import io.fabric8.kubernetes.api.model.ContainerStatus;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.Quantity;
import io.fabric8.kubernetes.api.model.batch.v1.Job;
import io.fabric8.kubernetes.api.model.batch.v1.JobBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import org.jboss.logging.Logger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@ApplicationScoped
@Typed(KubernetesJobExecutor.class) // only injectable via ExecutorProducer
public class KubernetesJobExecutor implements CodeExecutor {

    private static final Logger LOG = Logger.getLogger(KubernetesJobExecutor.class);
    private static final String APP_LABEL = "coderunner-job";
    private static final long RUNNER_UID = 10001L;

    private final KubernetesClient client;
    private final RunnerConfig config;

    public KubernetesJobExecutor(KubernetesClient client, RunnerConfig config) {
        this.client = client;
        this.config = config;
    }

    @Override
    public RunResult execute(RunRequest request) {
        long start = System.currentTimeMillis();
        String ns = config.kubernetes().namespace();
        String name = "run-" + UUID.randomUUID().toString().substring(0, 13);

        try {
            Map<String, String> files = new HashMap<>(request.modules());
            files.put(request.language().entryFile(), request.code());
            files.put("stdin.txt", request.stdin() == null ? "" : request.stdin());
            ConfigMap source = new ConfigMapBuilder()
                    .withNewMetadata().withName(name).withNamespace(ns)
                    .addToLabels("app", APP_LABEL).endMetadata()
                    .withData(files)
                    .build();
            client.configMaps().inNamespace(ns).resource(source).create();
            Job job = buildJob(name, ns, config.image(request.language()));
            client.batch().v1().jobs().inNamespace(ns).resource(job).create();

            // Headroom over the in-container timeouts for scheduling and image pull.
            long waitSeconds = config.compileTimeout().toSeconds() + config.timeout().toSeconds() + 30;
            Job finished = client.batch().v1().jobs().inNamespace(ns).withName(name)
                    .waitUntilCondition(KubernetesJobExecutor::isFinished, waitSeconds, TimeUnit.SECONDS);

            Optional<Pod> pod = findPod(ns, name);
            String logs = pod.map(p -> client.pods().inNamespace(ns).withName(p.getMetadata().getName()).getLog())
                    .orElse("");
            Integer exit = pod.flatMap(KubernetesJobExecutor::exitCode).orElse(null);

            return new RunResult(resolveStatus(exit, finished), exit, Output.truncate(logs, config.maxOutputChars()), "",
                    System.currentTimeMillis() - start);
        } catch (KubernetesClientException e) {
            LOG.errorf(e, "Kubernetes execution of %s failed", name);
            boolean timedOut = e.getCause() instanceof java.util.concurrent.TimeoutException;
            return new RunResult(timedOut ? RunStatus.TIMEOUT : RunStatus.INTERNAL_ERROR, null, "",
                    timedOut ? "Time limit exceeded" : "Internal error, see server logs",
                    System.currentTimeMillis() - start);
        } finally {
            cleanup(ns, name);
        }
    }

    private Job buildJob(String name, String ns, String image) {
        Map<String, Quantity> limits = Map.of(
                "memory", new Quantity(config.memoryLimit()),
                "cpu", new Quantity(config.cpuLimit()),
                "ephemeral-storage", new Quantity("512Mi"));
        Map<String, Quantity> requests = Map.of(
                "memory", new Quantity("64Mi"),
                "cpu", new Quantity("100m"));

        return new JobBuilder()
                .withNewMetadata().withName(name).withNamespace(ns)
                    .addToLabels("app", APP_LABEL).endMetadata()
                .withNewSpec()
                    .withBackoffLimit(0)
                    .withActiveDeadlineSeconds(config.compileTimeout().toSeconds() + config.timeout().toSeconds() + 20)
                    .withTtlSecondsAfterFinished(60)
                    .withNewTemplate()
                        .withNewMetadata().addToLabels("app", APP_LABEL).endMetadata() // job-name label is added by the Job controller
                        .withNewSpec()
                            .withRestartPolicy("Never")
                            .withAutomountServiceAccountToken(false)
                            .withEnableServiceLinks(false)
                            .withNewSecurityContext()
                                .withRunAsNonRoot(true)
                                .withRunAsUser(RUNNER_UID)
                                .withRunAsGroup(RUNNER_UID)
                                .withNewSeccompProfile().withType("RuntimeDefault").endSeccompProfile()
                            .endSecurityContext()
                            .addNewContainer()
                                .withName("runner")
                                .withImage(image)
                                .withImagePullPolicy("IfNotPresent")
                                .addNewEnv().withName("RUN_TIMEOUT")
                                    .withValue(String.valueOf(config.timeout().toSeconds())).endEnv()
                                .addNewEnv().withName("COMPILE_TIMEOUT")
                                    .withValue(String.valueOf(config.compileTimeout().toSeconds())).endEnv()
                                .withNewResources().withLimits(limits).withRequests(requests).endResources()
                                .withNewSecurityContext()
                                    .withAllowPrivilegeEscalation(false)
                                    .withReadOnlyRootFilesystem(true)
                                    .withNewCapabilities().withDrop("ALL").endCapabilities()
                                .endSecurityContext()
                                .addNewVolumeMount().withName("code").withMountPath("/code").withReadOnly(true).endVolumeMount()
                                .addNewVolumeMount().withName("tmp").withMountPath("/tmp").endVolumeMount()
                            .endContainer()
                            .addNewVolume().withName("code")
                                .withNewConfigMap().withName(name).endConfigMap().endVolume()
                            .addNewVolume().withName("tmp")
                                .withNewEmptyDir().withSizeLimit(new Quantity("256Mi")).endEmptyDir().endVolume()
                        .endSpec()
                    .endTemplate()
                .endSpec()
                .build();
    }

    private static boolean isFinished(Job job) {
        if (job == null || job.getStatus() == null) {
            return false;
        }
        Integer succeeded = job.getStatus().getSucceeded();
        Integer failed = job.getStatus().getFailed();
        return (succeeded != null && succeeded > 0) || (failed != null && failed > 0);
    }

    /** A missing exit code means the pod never terminated, e.g. it was removed when the Job deadline passed. */
    static RunStatus resolveStatus(Integer exitCode, Job job) {
        if (exitCode != null) {
            return RunStatus.fromExitCode(exitCode);
        }
        return isDeadlineExceeded(job) ? RunStatus.TIMEOUT : RunStatus.INTERNAL_ERROR;
    }

    private static boolean isDeadlineExceeded(Job job) {
        return job != null && job.getStatus() != null && job.getStatus().getConditions() != null
                && job.getStatus().getConditions().stream()
                .anyMatch(c -> "DeadlineExceeded".equals(c.getReason()));
    }

    private Optional<Pod> findPod(String ns, String jobName) {
        List<Pod> pods = client.pods().inNamespace(ns).withLabel("job-name", jobName).list().getItems();
        return pods.stream().findFirst();
    }

    static Optional<Integer> exitCode(Pod pod) {
        if (pod.getStatus() == null || pod.getStatus().getContainerStatuses() == null) {
            return Optional.empty();
        }
        return pod.getStatus().getContainerStatuses().stream()
                .map(ContainerStatus::getState)
                .filter(s -> s != null && s.getTerminated() != null)
                .map(s -> s.getTerminated())
                .map(ContainerStateTerminated::getExitCode)
                .findFirst();
    }

    private void cleanup(String ns, String name) {
        try {
            client.batch().v1().jobs().inNamespace(ns).withName(name)
                    .withPropagationPolicy(io.fabric8.kubernetes.api.model.DeletionPropagation.BACKGROUND)
                    .delete();
            client.configMaps().inNamespace(ns).withName(name).delete();
        } catch (KubernetesClientException e) {
            LOG.warnf("Cleanup of %s failed (TTL controller will remove the Job): %s", name, e.getMessage());
        }
    }
}
