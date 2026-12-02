package com.coderunner.api;

import com.coderunner.model.Language;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.Arrays;
import java.util.List;

@Path("/api/v1/languages")
@Produces(MediaType.APPLICATION_JSON)
public class LanguageResource {

    public record LanguageInfo(String id, String name, String entryFile, List<String> extensions) {

        static LanguageInfo of(Language language) {
            return new LanguageInfo(language.id(), language.displayName(), language.entryFile(),
                    language.extensions());
        }
    }

    @GET
    public List<LanguageInfo> list() {
        return Arrays.stream(Language.values()).map(LanguageInfo::of).toList();
    }
}
