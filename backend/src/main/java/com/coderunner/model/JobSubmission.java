package com.coderunner.model;

import com.coderunner.validation.PlainText;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashMap;
import java.util.Map;

/**
 * Uploaded source files keyed by file name. A single file is always the entry point, whatever its name;
 * with several files, the language's {@link Language#entryFile()} is the entry point and the rest are modules.
 */
public record JobSubmission(
        Language language,
        @NotEmpty @Size(max = 21) Map<@Size(max = 100) String, @NotNull @Size(max = 64_000) @PlainText String> files,
        @Size(max = 64_000) @PlainText String stdin) {

    public JobSubmission {
        language = language == null ? Language.DEFAULT : language;
    }

    /** @throws IllegalArgumentException with a message suitable for the client */
    public RunRequest toRunRequest() {
        for (String name : files.keySet()) {
            if (!language.isValidFileName(name)) {
                throw new IllegalArgumentException(
                        "Unsupported file name '" + name + "': " + language.fileNameRule());
            }
        }
        if (files.size() == 1) {
            return new RunRequest(language, files.values().iterator().next(), stdin);
        }
        String entry = language.entryFile();
        if (!files.containsKey(entry)) {
            throw new IllegalArgumentException("When uploading several files, one of them must be " + entry);
        }
        Map<String, String> modules = new HashMap<>(files);
        String main = modules.remove(entry);
        return new RunRequest(language, main, stdin, modules);
    }
}
