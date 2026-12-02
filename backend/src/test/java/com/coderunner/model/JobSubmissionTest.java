package com.coderunner.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobSubmissionTest {

    @Test
    void singleFileIsEntryPointWhateverItsName() {
        RunRequest request = new JobSubmission(null, Map.of("hello.rs", "fn main() {}"), "in").toRunRequest();

        assertEquals(Language.RUST, request.language());
        assertEquals("fn main() {}", request.code());
        assertEquals("in", request.stdin());
        assertTrue(request.modules().isEmpty());
    }

    @Test
    void severalFilesUseMainRsAsEntryPoint() {
        RunRequest request = new JobSubmission(
                null, Map.of("main.rs", "mod greet; fn main() {}", "greet.rs", "pub fn hi() {}"), null).toRunRequest();

        assertEquals("mod greet; fn main() {}", request.code());
        assertEquals(Map.of("greet.rs", "pub fn hi() {}"), request.modules());
    }

    @Test
    void severalFilesWithoutMainRsAreRejected() {
        JobSubmission submission = new JobSubmission(null, Map.of("a.rs", "", "b.rs", ""), null);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, submission::toRunRequest);
        assertTrue(e.getMessage().contains("main.rs"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"main.txt", "../main.rs", "dir/main.rs", "my-module.rs", "1st.rs", ".rs", "main.RS"})
    void unsupportedFileNamesAreRejected(String name) {
        JobSubmission submission = new JobSubmission(null, Map.of(name, "fn main() {}"), null);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, submission::toRunRequest);
        assertTrue(e.getMessage().contains(name));
    }

    @Test
    void languageIsPassedOn() {
        RunRequest request = new JobSubmission(Language.RUST, Map.of("main.rs", "fn main() {}"), null).toRunRequest();

        assertEquals(Language.RUST, request.language());
    }

    @Test
    void fileNameErrorNamesTheLanguageRule() {
        JobSubmission submission = new JobSubmission(Language.RUST, Map.of("main.c", ""), null);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, submission::toRunRequest);
        assertTrue(e.getMessage().contains(".rs"), e.getMessage());
        assertTrue(e.getMessage().contains("Rust"), e.getMessage());
    }
}
