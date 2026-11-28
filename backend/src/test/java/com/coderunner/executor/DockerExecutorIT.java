package com.coderunner.executor;

import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Requires the Docker CLI on PATH and a locally built coderunner/rust-runner image. */
@EnabledIf("runnerImageAvailable")
class DockerExecutorIT extends ExecutorContractIT {

    private final DockerExecutor executor = new DockerExecutor(TestRunnerConfig.forExecutor("docker"));

    @Override
    CodeExecutor executor() {
        return executor;
    }

    @Test
    void stderrIsSeparatedFromStdout() {
        RunResult result = run("fn main() { println!(\"out\"); eprintln!(\"err\"); }");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("out\n", result.stdout());
        assertEquals("err\n", result.stderr());
    }

    /** Only the Docker executor is asserted: NetworkPolicy is not enforced on every cluster (e.g. Docker Desktop). */
    @Test
    void networkIsUnreachable() {
        RunResult result = run("""
                use std::net::TcpStream;
                use std::time::Duration;
                fn main() {
                    let addr = "1.1.1.1:80".parse().unwrap();
                    match TcpStream::connect_timeout(&addr, Duration::from_secs(1)) {
                        Ok(_) => println!("connected"),
                        Err(_) => println!("blocked"),
                    }
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("blocked\n", result.stdout());
    }

    static boolean runnerImageAvailable() {
        try {
            Process p = new ProcessBuilder("docker", "image", "inspect", "coderunner/rust-runner:latest")
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            return p.waitFor(20, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
