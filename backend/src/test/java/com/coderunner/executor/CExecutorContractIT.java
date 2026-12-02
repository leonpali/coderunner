package com.coderunner.executor;

import com.coderunner.model.Language;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.coderunner.executor.ExecutorContractIT.assertOutcome;
import static com.coderunner.executor.ExecutorContractIT.output;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

abstract class CExecutorContractIT {

    abstract CodeExecutor executor();

    RunResult run(String code) {
        return run(code, null);
    }

    RunResult run(String code, String stdin) {
        return executor().execute(new RunRequest(Language.C, code, stdin));
    }

    @Test
    void success() {
        RunResult result = run("""
                #include <stdio.h>
                int main(void) { puts("Hello from C!"); return 0; }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello from C!\n", result.stdout());
    }

    @Test
    void stdinIsPassedToProgram() {
        RunResult result = run("""
                #include <stdio.h>
                int main(void) {
                    char name[64];
                    if (scanf("%63s", name) != 1) return 1;
                    printf("Hello, %s!\\n", name);
                    return 0;
                }
                """, "C");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello, C!\n", result.stdout());
    }

    @Test
    void sourceFilesAndHeadersAreCompiledTogether() {
        RunResult result = executor().execute(new RunRequest(
                Language.C,
                """
                #include <stdio.h>
                #include "util.h"
                int main(void) { printf("%d\\n", square(7)); return 0; }
                """,
                null,
                Map.of(
                        "util.h", "#ifndef UTIL_H\n#define UTIL_H\nint square(int x);\n#endif\n",
                        "util.c", "#include \"util.h\"\nint square(int x) { return x * x; }\n")));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("49\n", result.stdout());
    }

    @Test
    void mathLibraryIsLinked() {
        RunResult result = run("""
                #include <math.h>
                #include <stdio.h>
                int main(void) {
                    double x;
                    if (scanf("%lf", &x) != 1) return 1;
                    printf("%.0f\\n", sqrt(x));
                    return 0;
                }
                """, "144");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("12\n", result.stdout());
    }

    @Test
    void compileErrorReturnsCompilerOutput() {
        RunResult result = run("int main(void) { return undefined_variable; }");

        assertOutcome(result, RunStatus.COMPILE_ERROR, 100);
        assertTrue(result.stdout().contains("error: 'undefined_variable' undeclared"), result.stdout());
    }

    /** What a single uploaded .h file turns into: it's written as main.c and has no main. */
    @Test
    void missingMainIsCompileError() {
        RunResult result = run("int square(int x);\n");

        assertOutcome(result, RunStatus.COMPILE_ERROR, 100);
        assertTrue(result.stdout().contains("undefined reference to `main'"), result.stdout());
    }

    @Test
    void warningsDontFailTheBuild() {
        RunResult result = run("""
                #include <stdio.h>
                int main(void) { int unused; puts("ran"); return 0; }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertTrue(result.stdout().contains("warning: unused variable 'unused'"), result.stdout());
        assertTrue(result.stdout().endsWith("ran\n"), result.stdout());
    }

    @Test
    void segfaultIsRuntimeError() {
        // Both volatiles are needed, or -O2 drops the store.
        RunResult result = run("int main(void) { volatile int *volatile p = 0; *p = 1; return 0; }");

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 139);
    }

    @Test
    void abortIsRuntimeError() {
        RunResult result = run("#include <stdlib.h>\nint main(void) { abort(); }");

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 134);
    }

    @Test
    void customExitCodeIsPassedThrough() {
        assertOutcome(run("int main(void) { return 3; }"), RunStatus.RUNTIME_ERROR, 3);
        assertOutcome(run("#include <stdlib.h>\nint main(void) { exit(42); }"), RunStatus.RUNTIME_ERROR, 42);
    }

    @Test
    void infiniteLoopTimesOut() {
        RunResult result = run("int main(void) { volatile int x = 0; for (;;) x++; }");

        assertOutcome(result, RunStatus.TIMEOUT, 124);
    }

    @Test
    void programIgnoringSigtermIsKilledAndTimesOut() {
        RunResult result = run("""
                #include <signal.h>
                int main(void) { signal(SIGTERM, SIG_IGN); volatile int x = 0; for (;;) x++; }
                """);

        assertOutcome(result, RunStatus.TIMEOUT, 124);
    }

    /** The pages are written to, because untouched malloc'd memory isn't charged to the cgroup. */
    @Test
    void exceedingMemoryLimitIsKilled() {
        RunResult result = run("""
                #include <stdlib.h>
                #include <string.h>
                int main(void) {
                    for (;;) {
                        char *volatile p = malloc(10000000);
                        if (!p) return 1;
                        memset(p, 1, 10000000);
                    }
                }
                """);

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 137);
    }

    @Test
    void outputIsTruncated() {
        RunResult result = run("""
                #include <stdio.h>
                int main(void) { for (int i = 0; i < 10000; i++) puts("0123456789"); return 0; }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertTrue(result.stdout().endsWith("[output truncated]"));
        assertTrue(result.stdout().length() < TestRunnerConfig.MAX_OUTPUT_CHARS + 100);
    }

    @Test
    void sourceIsReadOnly() {
        RunResult result = run("""
                #include <stdio.h>
                int main(void) {
                    FILE *f = fopen("/code/main.c", "w");
                    puts(f ? "writable" : "read-only");
                    return 0;
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("read-only\n", result.stdout());
    }

    @Test
    void runsAsNonRoot() {
        RunResult result = run("""
                #include <stdio.h>
                #include <unistd.h>
                int main(void) { printf("%d\\n", (int) getuid()); return 0; }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("10001\n", result.stdout());
    }

    /**
     * Fails on clusters whose CNI doesn't enforce NetworkPolicy, e.g. Docker Desktop's built-in Kubernetes.
     * The send timeout also bounds connect(), which would otherwise outlast the run timeout when packets are dropped.
     */
    @Test
    void networkIsUnreachable() {
        RunResult result = run("""
                #include <arpa/inet.h>
                #include <stdio.h>
                #include <sys/socket.h>
                #include <sys/time.h>
                #include <unistd.h>
                static void probe(const char *ip, int port) {
                    struct sockaddr_in addr = { .sin_family = AF_INET, .sin_port = htons(port) };
                    inet_pton(AF_INET, ip, &addr.sin_addr);
                    int fd = socket(AF_INET, SOCK_STREAM, 0);
                    struct timeval timeout = { .tv_sec = 1 };
                    setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof timeout);
                    int ok = connect(fd, (struct sockaddr *) &addr, sizeof addr) == 0;
                    printf("%s:%d %s\\n", ip, port, ok ? "connected" : "blocked");
                    close(fd);
                }
                int main(void) {
                    probe("1.1.1.1", 80);
                    probe("10.96.0.1", 443);
                    return 0;
                }
                """);

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("1.1.1.1:80 blocked\n10.96.0.1:443 blocked\n", output(result));
    }
}
