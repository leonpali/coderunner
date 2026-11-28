package com.coderunner.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RunStatusTest {

    @ParameterizedTest(name = "exit {0} -> {1}")
    @CsvSource({
            "0,   SUCCESS",
            "100, COMPILE_ERROR",
            "124, TIMEOUT",
            "101, RUNTIME_ERROR", // Rust panic
            "137, RUNTIME_ERROR", // SIGKILL before the deadline, e.g. OOM
            "139, RUNTIME_ERROR", // SIGSEGV
            "1,   RUNTIME_ERROR",
            "2,   RUNTIME_ERROR",
            "99,  RUNTIME_ERROR",
            "123, RUNTIME_ERROR",
            "125, RUNTIME_ERROR",
            "255, RUNTIME_ERROR",
            "-1,  RUNTIME_ERROR"
    })
    void mapsRunnerExitCodes(int exitCode, RunStatus expected) {
        assertEquals(expected, RunStatus.fromExitCode(exitCode));
    }
}
