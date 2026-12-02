package com.coderunner.model;

import com.coderunner.validation.PlainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * @param code     the entry point, written as the language's {@link Language#entryFile()}
 * @param modules  additional source files placed next to the entry point, e.g. greet.rs for Rust's
 *                 {@code mod greet;}. Subdirectories are not supported.
 */
public record RunRequest(
        Language language,
        @NotBlank @Size(max = 64_000) @PlainText String code,
        @Size(max = 64_000) @PlainText String stdin,
        @Size(max = 20) Map<String, @Size(max = 64_000) @PlainText String> modules) {

    /**
     * Module names become file names in the sandbox, so they are checked on construction rather than by
     * bean validation: an unchecked RunRequest must never reach an executor.
     */
    public RunRequest {
        language = language == null ? Language.DEFAULT : language;
        modules = modules == null ? Map.of() : Map.copyOf(modules);
        for (String name : modules.keySet()) {
            if (!language.isValidFileName(name) || name.equals(language.entryFile())) {
                throw new IllegalArgumentException("Invalid module file name '" + name + "'");
            }
        }
    }

    public RunRequest(Language language, String code, String stdin) {
        this(language, code, stdin, Map.of());
    }
}
