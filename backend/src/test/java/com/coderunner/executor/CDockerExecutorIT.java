package com.coderunner.executor;

import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import static com.coderunner.executor.ExecutorContractIT.assertOutcome;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Requires the Docker CLI on PATH and a locally built coderunner/c-runner image. */
@EnabledIf("cImageAvailable")
class CDockerExecutorIT extends CExecutorContractIT {

    private final DockerExecutor executor = new DockerExecutor(TestRunnerConfig.forExecutor("docker"));

    @Override
    CodeExecutor executor() {
        return executor;
    }

    @Test
    void stderrIsSeparatedFromStdout() {
        RunResult result = run("""
                #include <stdio.h>
                int main(void) { puts("out"); fputs("err\\n", stderr); return 0; }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("out\n", result.stdout());
        assertEquals("err\n", result.stderr());
    }

    static boolean cImageAvailable() {
        return DockerExecutorIT.imageAvailable(TestRunnerConfig.C_IMAGE);
    }
}
