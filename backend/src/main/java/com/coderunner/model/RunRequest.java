package com.coderunner.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * @param modules additional source files placed next to main.rs, so {@code mod greet;} resolves to greet.rs.
 *                Subdirectories are not supported.
 */
public record RunRequest(
        @NotBlank @Size(max = 64_000) String code,
        @Size(max = 64_000) String stdin,
        @Size(max = 20) Map<@Pattern(regexp = MODULE_NAME) String, @Size(max = 64_000) String> modules) {

    public static final String MODULE_NAME = "[A-Za-z_][A-Za-z0-9_]*\\.rs";

    public RunRequest {
        modules = modules == null ? Map.of() : Map.copyOf(modules);
    }

    public RunRequest(String code, String stdin) {
        this(code, stdin, Map.of());
    }

    @AssertTrue(message = "main.rs cannot be passed as a module")
    public boolean isMainNotAModule() {
        return !modules.containsKey("main.rs");
    }
}
