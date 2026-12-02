package com.coderunner.executor;

import com.coderunner.model.Language;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.util.Map;

import static com.coderunner.executor.ExecutorContractIT.assertOutcome;
import static com.coderunner.executor.ExecutorContractIT.output;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Requires the Docker CLI on PATH and a locally built coderunner/java-runner image. */
@EnabledIf("javaImageAvailable")
class JavaDockerExecutorIT {

    private final DockerExecutor executor = new DockerExecutor(TestRunnerConfig.forExecutor("docker"));

    private RunResult run(String code) {
        return run(code, null, Map.of());
    }

    private RunResult run(String code, String stdin, Map<String, String> modules) {
        return executor.execute(new RunRequest(Language.JAVA, code, stdin, modules));
    }

    private static String main(String body) {
        return "public class Main { public static void main(String[] args) throws Exception { " + body + " } }";
    }

    @Test
    void helloWorld() {
        RunResult result = run(main("System.out.println(\"Hello from Java!\");"));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello from Java!\n", result.stdout());
        assertEquals("", result.stderr());
    }

    @Test
    void stdinIsPassedToProgram() {
        RunResult result = run("""
                import java.util.Scanner;
                public class Main {
                    public static void main(String[] args) {
                        System.out.println("Hello, " + new Scanner(System.in).nextLine().trim() + "!");
                    }
                }
                """, "Java", Map.of());

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello, Java!\n", result.stdout());
    }

    @Test
    void helperClassesAreCompiledAlongsideMain() {
        RunResult result = run(main("System.out.println(Greeter.greet(\"module\"));"), null,
                Map.of("Greeter.java", "public class Greeter { static String greet(String s) { return \"Hello from a \" + s + \"!\"; } }"));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("Hello from a module!\n", result.stdout());
    }

    /** A single upload is saved as Main.java whatever its name, so its public class may not be Main. */
    @Test
    void singleFileWithOtherPublicClassRuns() {
        RunResult result = run("public class Hello { public static void main(String[] args) { System.out.println(\"hi\"); } }");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("hi\n", result.stdout());
    }

    @Test
    void singleFileWithOtherNonPublicClassRuns() {
        RunResult result = run("class Hello { public static void main(String[] args) { System.out.println(\"hi\"); } }");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("hi\n", result.stdout());
    }

    @Test
    void compactSourceFileRuns() {
        RunResult result = run("void main() { IO.println(\"compact\"); }");

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("compact\n", result.stdout());
    }

    @Test
    void entryFileWithoutRunnableClassIsCompileError() {
        RunResult result = run("class Hello { public static void main(String[] args) {} }", null,
                Map.of("Helper.java", "class Helper {}"));

        assertOutcome(result, RunStatus.COMPILE_ERROR, 100);
        assertTrue(result.stdout().contains("No class to run"), result.stdout());
    }

    @Test
    void compileErrorReturnsCompilerOutput() {
        RunResult result = run(main("int x = \"nope\";"));

        assertOutcome(result, RunStatus.COMPILE_ERROR, 100);
        assertTrue(result.stdout().contains("Main.java:1: error: incompatible types"), result.stdout());
    }

    @Test
    void uncaughtExceptionIsRuntimeError() {
        RunResult result = run(main("int[] a = new int[1]; System.out.println(a[3]);"));

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 1);
        assertTrue(result.stderr().contains("ArrayIndexOutOfBoundsException"), output(result));
    }

    @Test
    void customExitCodeIsPassedThrough() {
        assertOutcome(run(main("System.exit(3);")), RunStatus.RUNTIME_ERROR, 3);
    }

    @Test
    void infiniteLoopTimesOut() {
        assertOutcome(run(main("while (true) { Thread.onSpinWait(); }")), RunStatus.TIMEOUT, 124);
    }

    /** The heap is capped below the container limit, so the JVM fails with OutOfMemoryError instead of being killed. */
    @Test
    void exceedingMemoryLimitIsRuntimeError() {
        RunResult result = run(main("var l = new java.util.ArrayList<byte[]>(); while (true) l.add(new byte[10_000_000]);"));

        assertOutcome(result, RunStatus.RUNTIME_ERROR, 1);
        assertTrue(result.stderr().contains("java.lang.OutOfMemoryError"), output(result));
    }

    @Test
    void outputIsTruncated() {
        RunResult result = run(main("for (int i = 0; i < 10_000; i++) System.out.println(\"0123456789\");"));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertTrue(result.stdout().endsWith("[output truncated]"));
        assertTrue(result.stdout().length() < TestRunnerConfig.MAX_OUTPUT_CHARS + 100);
    }

    @Test
    void sourceIsReadOnly() {
        RunResult result = run(main("""
                try {
                    java.nio.file.Files.writeString(java.nio.file.Path.of("/code/Main.java"), "x");
                    System.out.println("writable");
                } catch (java.io.IOException e) {
                    System.out.println("read-only");
                }
                """));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("read-only\n", result.stdout());
    }

    @Test
    void runsAsNonRoot() {
        RunResult result = run(main("""
                java.nio.file.Files.readAllLines(java.nio.file.Path.of("/proc/self/status")).stream()
                        .filter(l -> l.startsWith("Uid:"))
                        .forEach(l -> System.out.println(l.split("\\\\s+")[1]));
                """));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("10001\n", result.stdout());
    }

    @Test
    void networkIsUnreachable() {
        RunResult result = run(main("""
                for (String host : new String[] {"1.1.1.1", "10.96.0.1"}) {
                    try (var s = new java.net.Socket()) {
                        s.connect(new java.net.InetSocketAddress(host, 80), 1000);
                        System.out.println(host + " connected");
                    } catch (java.io.IOException e) {
                        System.out.println(host + " blocked");
                    }
                }
                """));

        assertOutcome(result, RunStatus.SUCCESS, 0);
        assertEquals("1.1.1.1 blocked\n10.96.0.1 blocked\n", result.stdout());
    }

    static boolean javaImageAvailable() {
        return DockerExecutorIT.imageAvailable(TestRunnerConfig.JAVA_IMAGE);
    }
}
