package com.coderunner.model;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.List;
import java.util.regex.Pattern;

/**
 * @param entryFile  the file name the entry point is written to, and the name a multi-file upload must include
 * @param extensions with the dot; the first is the entry point's
 */
public enum Language {

    RUST("rust", "Rust", "main.rs", List.of(".rs")),
    C("c", "C", "main.c", List.of(".c", ".h")),
    JAVA("java", "Java", "Main.java", List.of(".java"));

    public static final Language DEFAULT = RUST;

    /** A file name is an identifier plus an extension, so it can't be a path and can't collide with stdin.txt. */
    private static final String BASE_NAME = "[A-Za-z_][A-Za-z0-9_]*";

    private final String id;
    private final String displayName;
    private final String entryFile;
    private final List<String> extensions;
    private final Pattern fileName;

    Language(String id, String displayName, String entryFile, List<String> extensions) {
        this.id = id;
        this.displayName = displayName;
        this.entryFile = entryFile;
        this.extensions = List.copyOf(extensions);
        this.fileName = Pattern.compile(BASE_NAME + "(" + String.join("|", extensions.stream().map(Pattern::quote).toList()) + ")");
        if (!this.fileName.matcher(entryFile).matches()) {
            throw new IllegalStateException(id + ": entry file " + entryFile + " doesn't match its own file name rule");
        }
    }

    @JsonValue
    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String entryFile() {
        return entryFile;
    }

    public List<String> extensions() {
        return extensions;
    }

    public boolean isValidFileName(String name) {
        return fileName.matcher(name).matches();
    }

    public String fileNameRule() {
        return "only " + String.join(" and ", extensions) + " files with names made of letters, digits and"
                + " underscores are allowed for " + displayName;
    }
}
