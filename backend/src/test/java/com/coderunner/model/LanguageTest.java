package com.coderunner.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageTest {

    @ParameterizedTest
    @EnumSource(Language.class)
    void entryFileIsAValidFileName(Language language) {
        assertTrue(language.isValidFileName(language.entryFile()));
        assertTrue(language.entryFile().endsWith(language.extensions().get(0)));
    }

    @ParameterizedTest
    @EnumSource(Language.class)
    void everyExtensionIsAccepted(Language language) {
        for (String ext : language.extensions()) {
            assertTrue(language.isValidFileName("helper_2" + ext), ext);
        }
    }

    /** These would escape /code or overwrite the stdin file if they reached an executor. */
    @ParameterizedTest
    @ValueSource(strings = {"../x", "dir/x", "/abs/x", "..\\x", "x\u0000", "1st", ".", "my-file", "stdin.txt"})
    void pathLikeNamesAreRejectedForEveryLanguage(String base) {
        for (Language language : Language.values()) {
            for (String ext : language.extensions()) {
                String name = base.equals("stdin.txt") ? base : base + ext;
                assertFalse(language.isValidFileName(name), language + ": " + name);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Language.class)
    void entryFileCantBeAModule(Language language) {
        assertThrows(IllegalArgumentException.class,
                () -> new RunRequest(language, "x", null, Map.of(language.entryFile(), "x")));
    }

    @Test
    void idsAreUniqueAndLowercase() {
        var ids = Arrays.stream(Language.values()).map(Language::id).toList();
        assertEquals(ids.size(), new HashSet<>(ids).size());
        ids.forEach(id -> assertEquals(id.toLowerCase(), id));
    }

    @Test
    void omittedLanguageDefaultsToRust() {
        assertEquals(Language.RUST, new RunRequest(null, "fn main() {}", null).language());
    }
}
