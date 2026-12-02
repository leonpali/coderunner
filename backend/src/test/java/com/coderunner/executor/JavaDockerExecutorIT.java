package com.coderunner.executor;

import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import static com.coderunner.executor.ExecutorContractIT.assertOutcome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Requires the Docker CLI on PATH and a locally built coderunner/java-runner image. */
@EnabledIf("javaImageAvailable")
class JavaDockerExecutorIT extends JavaExecutorContractIT {

    private final DockerExecutor executor = new DockerExecutor(TestRunnerConfig.forExecutor("docker"));

    @Override
    CodeExecutor executor() {
        return executor;
    }

    @Test
    void jvmPrintsNothingOnStderr() {
        RunResult result = run(main("System.out.println(\"Hello from Java!\");"));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello from Java!\n", result.stdout());
        assertEquals("", result.stderr());
    }

    @Test
    void stackTraceGoesToStderr() {
        RunResult result = run(main("System.out.println(\"before\"); throw new IllegalStateException(\"boom\");"));

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 1);
        assertEquals("before\n", result.stdout());
        assertTrue(result.stderr().contains("java.lang.IllegalStateException: boom"), result.stderr());
        assertFalse(result.stderr().contains("before"), result.stderr());
    }

    @Test
    void outOfMemoryErrorGoesToStderr() {
        RunResult result = run(main("var l = new java.util.ArrayList<byte[]>(); while (true) l.add(new byte[10_000_000]);"));

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 1);
        assertTrue(result.stderr().contains("java.lang.OutOfMemoryError"), result.stderr());
    }

    static boolean javaImageAvailable() {
        return DockerExecutorIT.imageAvailable(TestRunnerConfig.JAVA_IMAGE);
    }
}
