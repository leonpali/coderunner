package com.coderunner.model;

public enum RunStatus {
    SUCCESS,
    COMPILE_ERROR,
    RUNTIME_ERROR,
    TIMEOUT,
    INTERNAL_ERROR;

    /** Exit codes are defined by runner-image/run.sh. */
    public static RunStatus fromExitCode(int code) {
        return switch (code) {
            case 0 -> SUCCESS;
            case 100 -> COMPILE_ERROR;
            case 124 -> TIMEOUT;
            default -> RUNTIME_ERROR;
        };
    }
}
