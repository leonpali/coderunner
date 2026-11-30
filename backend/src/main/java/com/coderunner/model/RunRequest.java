package com.coderunner.model;

import com.coderunner.validation.PlainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * @param modules additional source files placed next to main.rs, so {@code mod greet;} resolves to greet.rs.
 *                Subdirectories are not supported.
 */
public record RunRequest(
        @NotBlank @Size(max = 64_000) @PlainText String code,
        @Size(max = 64_000) @PlainText String stdin,
        @Size(max = 20) Map<String, @Size(max = 64_000) @PlainText String> modules) {

    private static final Pattern MODULE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*\\.rs");

    /**
     * Module names become file names in the sandbox, so they are checked on construction rather than by
     * bean validation: an unchecked RunRequest must never reach an executor.
     */
    public RunRequest {
        modules = modules == null ? Map.of() : Map.copyOf(modules);
        for (String name : modules.keySet()) {
            if (!isValidModuleName(name)) {
                throw new IllegalArgumentException("Invalid module file name '" + name + "'");
            }
        }
    }

    public RunRequest(String code, String stdin) {
        this(code, stdin, Map.of());
    }

    public static boolean isValidFileName(String name) {
        return MODULE_NAME.matcher(name).matches();
    }

    private static boolean isValidModuleName(String name) {
        return isValidFileName(name) && !name.equals("main.rs");
    }
}
