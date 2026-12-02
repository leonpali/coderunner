package com.coderunner.executor;

import com.coderunner.model.Language;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

abstract class ExecutorContractIT {

    abstract CodeExecutor executor();

    RunResult run(String code) {
        return run(code, null);
    }

    RunResult run(String code, String stdin) {
        return executor().execute(new RunRequest(Language.RUST, code, stdin));
    }

    /** The Kubernetes executor returns stderr combined with stdout. */
    static String output(RunResult result) {
        return result.stdout() + result.stderr();
    }

    static void assertOutcome(RunResult result, RunStatus status, Integer exitCode) {
        assertAll(
                () -> assertEquals(status, result.status(), () -> "output was: " + output(result)),
                () -> assertEquals(exitCode, result.exitCode()));
    }

    @Test
    void success() {
        RunResult result = run("fn main() { println!(\"Hello from Rust!\"); }");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello from Rust!\n", result.stdout());
    }

    @Test
    void stdinIsPassedToProgram() {
        RunResult result = run("""
                use std::io::Read;
                fn main() {
                    let mut s = String::new();
                    std::io::stdin().read_to_string(&mut s).unwrap();
                    println!("Hello, {}!", s.trim());
                }
                """, "Rust");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello, Rust!\n", result.stdout());
    }

    @Test
    void stdinIsEmptyWhenOmitted() {
        RunResult result = run("""
                use std::io::Read;
                fn main() {
                    let mut s = String::new();
                    std::io::stdin().read_to_string(&mut s).unwrap();
                    println!("{}", s.len());
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("0\n", result.stdout());
    }

    @Test
    void modulesAreCompiledAlongsideMain() {
        RunResult result = executor().execute(new RunRequest(
                Language.RUST,
                "mod greet;\nfn main() { greet::hello(); }",
                null,
                Map.of("greet.rs", "pub fn hello() { println!(\"Hello from a module!\"); }")));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello from a module!\n", result.stdout());
    }

    @Test
    void compileErrorReturnsCompilerOutput() {
        RunResult result = run("fn main() { let x: i32 = \"nope\"; }");

        assertOutcome(result, RunStatus.COMPILE_ERROR, 100);
        assertTrue(result.stdout().contains("error[E0308]"), result.stdout());
    }

    @Test
    void panicIsRuntimeError() {
        RunResult result = run("fn main() { let v: Vec<i32> = vec![]; println!(\"{}\", v[3]); }");

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 101);
        assertTrue(output(result).contains("index out of bounds"), output(result));
    }

    @Test
    void customExitCodeIsPassedThrough() {
        RunResult result = run("fn main() { std::process::exit(3); }");

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 3);
    }

    @Test
    void infiniteLoopTimesOut() {
        RunResult result = run("fn main() { loop { std::hint::black_box(0); } }");

        assertOutcome(result, RunStatus.TIMEOUT, 124);
    }

    @Test
    void programIgnoringSigtermIsKilledAndTimesOut() {
        RunResult result = run("""
                fn main() {
                    unsafe { libc_signal(15, 1); } // SIG_IGN for SIGTERM
                    loop { std::hint::black_box(0); }
                }
                extern "C" { #[link_name = "signal"] fn libc_signal(sig: i32, handler: usize) -> usize; }
                """);

        assertOutcome(result, RunStatus.TIMEOUT, 124);
    }

    @Test
    void exceedingMemoryLimitIsKilled() {
        RunResult result = run("""
                fn main() {
                    let mut v: Vec<Vec<u8>> = Vec::new();
                    loop { v.push(std::hint::black_box(vec![1u8; 10_000_000])); }
                }
                """);

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 137);
    }

    @Test
    void outputIsTruncated() {
        RunResult result = run("fn main() { for _ in 0..10_000 { println!(\"0123456789\"); } }");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertTrue(result.stdout().endsWith("[output truncated]"));
        assertTrue(result.stdout().length() < TestRunnerConfig.MAX_OUTPUT_CHARS + 100);
    }

    /** Known limitation: the runner reserves exit codes 100 and 124 (see run.sh). */
    @Test
    void programExitingWithReservedCodeIsMisreported() {
        assertOutcome(run("fn main() { std::process::exit(100); }"), RunStatus.COMPILE_ERROR, 100);
        assertOutcome(run("fn main() { std::process::exit(124); }"), RunStatus.TIMEOUT, 124);
    }

    @Test
    void sourceIsReadOnly() {
        RunResult result = run("""
                fn main() {
                    match std::fs::write("/code/main.rs", "x") {
                        Ok(_) => println!("writable"),
                        Err(_) => println!("read-only"),
                    }
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("read-only\n", result.stdout());
    }

    @Test
    void runsAsNonRoot() {
        RunResult result = run("""
                fn main() {
                    let status = std::fs::read_to_string("/proc/self/status").unwrap();
                    let uid = status.lines().find(|l| l.starts_with("Uid:")).unwrap();
                    println!("{}", uid.split_whitespace().nth(1).unwrap());
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("10001\n", result.stdout());
    }

    /** Fails on clusters whose CNI doesn't enforce NetworkPolicy, e.g. Docker Desktop's built-in Kubernetes. */
    @Test
    void networkIsUnreachable() {
        RunResult result = run("""
                use std::net::TcpStream;
                use std::time::Duration;
                fn main() {
                    for target in ["1.1.1.1:80", "10.96.0.1:443"] {
                        let addr = target.parse().unwrap();
                        match TcpStream::connect_timeout(&addr, Duration::from_secs(1)) {
                            Ok(_) => println!("{target} connected"),
                            Err(_) => println!("{target} blocked"),
                        }
                    }
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("1.1.1.1:80 blocked\n10.96.0.1:443 blocked\n", output(result));
    }

    @Test
    void silentProgramReturnsEmptyOutput() {
        RunResult result = run("fn main() {}");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("", output(result));
    }
}
