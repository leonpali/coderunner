package com.coderunner.executor;

import com.coderunner.config.RunnerConfig;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import org.jboss.logging.Logger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Keep the sandbox flags in sync with the Job spec in {@link KubernetesJobExecutor}. */
@ApplicationScoped
@Typed(DockerExecutor.class) // only injectable via ExecutorProducer
public class DockerExecutor implements CodeExecutor {

    private static final Logger LOG = Logger.getLogger(DockerExecutor.class);

    private final RunnerConfig config;

    public DockerExecutor(RunnerConfig config) {
        this.config = config;
    }

    @Override
    public RunResult execute(RunRequest request) {
        long start = System.currentTimeMillis();
        String name = "coderunner-" + UUID.randomUUID();
        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("coderunner-");
            Files.writeString(workDir.resolve(request.language().entryFile()), request.code());
            Files.writeString(workDir.resolve("stdin.txt"), request.stdin() == null ? "" : request.stdin());
            for (Map.Entry<String, String> module : request.modules().entrySet()) {
                Files.writeString(workDir.resolve(module.getKey()), module.getValue());
            }

            List<String> cmd = List.of(
                    "docker", "run", "--rm", "--name", name,
                    "--network", "none",
                    "--read-only",
                    "--tmpfs", "/tmp:rw,exec,size=256m",
                    "--memory", toDockerMemory(config.memoryLimit()),
                    "--memory-swap", toDockerMemory(config.memoryLimit()),
                    "--cpus", config.cpuLimit(),
                    "--pids-limit", "128",
                    "--cap-drop", "ALL",
                    "--security-opt", "no-new-privileges",
                    "-e", "RUN_TIMEOUT=" + config.timeout().toSeconds(),
                    "-e", "COMPILE_TIMEOUT=" + config.compileTimeout().toSeconds(),
                    "-v", workDir.toAbsolutePath() + ":/code:ro",
                    config.image(request.language()));

            Process process = new ProcessBuilder(cmd).start();
            CompletableFuture<String> stdout = readAsync(process.getInputStream());
            CompletableFuture<String> stderr = readAsync(process.getErrorStream());

            // Headroom over the in-container timeouts for container startup.
            long waitSeconds = config.compileTimeout().toSeconds() + config.timeout().toSeconds() + 15;
            if (!process.waitFor(waitSeconds, TimeUnit.SECONDS)) {
                new ProcessBuilder("docker", "kill", name).start().waitFor(5, TimeUnit.SECONDS);
                process.destroyForcibly();
                return new RunResult(RunStatus.TIMEOUT, null, "", "Time limit exceeded",
                        System.currentTimeMillis() - start);
            }

            int exit = process.exitValue();
            int max = config.maxOutputChars();
            return new RunResult(RunStatus.fromExitCode(exit), exit,
                    Output.truncate(stdout.join(), max),
                    Output.truncate(stderr.join(), max),
                    System.currentTimeMillis() - start);
        } catch (IOException e) {
            LOG.error("Docker execution failed", e);
            return new RunResult(RunStatus.INTERNAL_ERROR, null, "", "Internal error, see server logs",
                    System.currentTimeMillis() - start);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new RunResult(RunStatus.INTERNAL_ERROR, null, "", "Interrupted",
                    System.currentTimeMillis() - start);
        } finally {
            deleteQuietly(workDir);
        }
    }

    static String toDockerMemory(String k8s) {
        return k8s.replace("Gi", "g").replace("Mi", "m").replace("Ki", "k");
    }

    private static CompletableFuture<String> readAsync(InputStream in) {
        return CompletableFuture.supplyAsync(() -> {
            try (in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                in.transferTo(out);
                return out.toString(StandardCharsets.UTF_8);
            } catch (IOException e) {
                return "";
            }
        });
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (var files = Files.walk(dir)) {
            files.sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
        }
    }
}
