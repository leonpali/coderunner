package com.coderunner.model;

import com.coderunner.validation.PlainText;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashMap;
import java.util.Map;

/**
 * Uploaded source files keyed by file name. A single file is always the entry point, whatever its name;
 * with several files, main.rs is the entry point and the rest are modules.
 */
public record JobSubmission(
        @NotEmpty @Size(max = 21) Map<@Size(max = 100) String, @NotNull @Size(max = 64_000) @PlainText String> files,
        @Size(max = 64_000) @PlainText String stdin) {

    /** @throws IllegalArgumentException with a message suitable for the client */
    public RunRequest toRunRequest() {
        for (String name : files.keySet()) {
            if (!RunRequest.isValidFileName(name)) {
                throw new IllegalArgumentException(
                        "Unsupported file name '" + name + "': only .rs files named like Rust modules are allowed");
            }
        }
        if (files.size() == 1) {
            return new RunRequest(files.values().iterator().next(), stdin);
        }
        if (!files.containsKey("main.rs")) {
            throw new IllegalArgumentException("When uploading several files, one of them must be main.rs");
        }
        Map<String, String> modules = new HashMap<>(files);
        String main = modules.remove("main.rs");
        return new RunRequest(main, stdin, modules);
    }
}
