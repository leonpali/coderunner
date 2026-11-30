package com.coderunner.security;

import com.coderunner.executor.CodeExecutor;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import io.quarkus.test.InjectMock;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import io.restassured.config.EncoderConfig;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

import java.net.URL;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
class SecurityTest {

    private static final String VALID_SUBMISSION = "{\"files\":{\"main.rs\":\"fn main() {}\"}}";

    @InjectMock
    CodeExecutor executor;

    @TestHTTPResource("/")
    URL root;

    @BeforeEach
    void stubExecutor() {
        Mockito.when(executor.execute(Mockito.any())).thenReturn(new RunResult(RunStatus.SUCCESS, 0, "", "", 1));
    }

    private String ownOrigin() {
        return root.getProtocol() + "://" + root.getHost() + ":" + root.getPort();
    }

    private static RequestSpecification json() {
        return given().contentType(ContentType.JSON);
    }

    // --- CSRF ---

    @Test
    void crossSiteOriginIsRejected() {
        json().header("Origin", "https://evil.example").body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(403)
                .body("error", equalTo("Cross-site requests are not allowed"));
        Mockito.verifyNoInteractions(executor);
    }

    @Test
    void crossSiteOriginIsRejectedOnSyncEndpoint() {
        json().header("Origin", "https://evil.example").body("{\"code\":\"fn main() {}\"}")
                .when().post("/api/v1/run")
                .then().statusCode(403);
    }

    @Test
    void lookalikeOriginIsRejected() {
        json().header("Origin", ownOrigin() + ".evil.example").body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(403);
    }

    /** Sandboxed iframes and some redirects send the literal origin "null". */
    @Test
    void nullOriginIsRejected() {
        json().header("Origin", "null").body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(403);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cross-site", "same-site"})
    void crossSiteFetchMetadataIsRejected(String site) {
        json().header("Sec-Fetch-Site", site).body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(403);
    }

    @Test
    void sameOriginRequestIsAccepted() {
        json().header("Origin", ownOrigin()).header("Sec-Fetch-Site", "same-origin").body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(202);
    }

    @Test
    void nonBrowserClientWithoutOriginIsAccepted() {
        json().body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(202);
    }

    /** HTML forms can only send these types; JSON is required so a cross-site form can't reach the API. */
    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/x-www-form-urlencoded", "multipart/form-data"})
    void formContentTypesAreRejected(String contentType) {
        given().config(RestAssured.config().encoderConfig(
                        EncoderConfig.encoderConfig().encodeContentTypeAs(contentType, ContentType.TEXT)))
                .contentType(contentType).body(VALID_SUBMISSION)
                .when().post("/api/v1/jobs")
                .then().statusCode(415);
    }

    @Test
    void corsPreflightIsNotGranted() {
        given().header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type")
                .when().options("/api/v1/jobs")
                .then().header("Access-Control-Allow-Origin", nullValue());
    }

    // --- Strict input ---

    @Test
    void unknownFieldsAreRejected() {
        json().body("{\"files\":{\"main.rs\":\"fn main() {}\"},\"admin\":true}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @Test
    void duplicateFileNamesAreRejected() {
        json().body("{\"files\":{\"main.rs\":\"fn main() {}\",\"main.rs\":\"fn main() { evil() }\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "1.5", "true", "[\"a\"]", "{\"a\":1}"})
    void nonStringStdinIsRejected(String value) {
        json().body("{\"files\":{\"main.rs\":\"fn main() {}\"},\"stdin\":" + value + "}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @Test
    void trailingContentIsRejected() {
        json().body(VALID_SUBMISSION + "{\"files\":{}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @Test
    void malformedJsonIsRejected() {
        json().body("{\"files\":")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\\u0000", "\\u001b[31m", "\\u0007", "\\u007f"})
    void controlCharactersInCodeAreRejected(String control) {
        json().body("{\"files\":{\"main.rs\":\"fn main() {}" + control + "\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
        Mockito.verifyNoInteractions(executor);
    }

    @Test
    void controlCharactersInStdinAreRejected() {
        json().body("{\"files\":{\"main.rs\":\"fn main() {}\"},\"stdin\":\"a\\u0000b\"}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @Test
    void tabsAndNewlinesAreAccepted() {
        json().body("{\"files\":{\"main.rs\":\"fn main() {\\r\\n\\tprintln!(\\\"x\\\");\\n}\"},\"stdin\":\"a\\tb\\nc\"}")
                .when().post("/api/v1/jobs")
                .then().statusCode(202);
    }

    @ParameterizedTest
    @ValueSource(strings = {"../etc/passwd", "..\\\\main.rs", "/abs.rs", "a/b.rs", "main.rs\\u0000.txt", "stdin.txt"})
    void pathLikeFileNamesAreRejected(String name) {
        json().body("{\"files\":{\"main.rs\":\"fn main() {}\",\"" + name + "\":\"x\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
        Mockito.verifyNoInteractions(executor);
    }

    @Test
    void overlongFileNameIsRejected() {
        json().body("{\"files\":{\"" + "a".repeat(101) + ".rs\":\"fn main() {}\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @Test
    void pathLikeModuleNameIsRejectedOnSyncEndpoint() {
        json().body("{\"code\":\"fn main() {}\",\"modules\":{\"../x.rs\":\"\"}}")
                .when().post("/api/v1/run")
                .then().statusCode(400);
        Mockito.verifyNoInteractions(executor);
    }

    @Test
    void mainRsAsModuleIsRejectedOnSyncEndpoint() {
        json().body("{\"code\":\"fn main() {}\",\"modules\":{\"main.rs\":\"\"}}")
                .when().post("/api/v1/run")
                .then().statusCode(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "..%2F..%2Fetc", "00000000-0000-0000-0000-00000000000Z", "%3Cscript%3E"})
    void malformedJobIdIsRejectedWithoutEchoingIt(String id) {
        given().urlEncodingEnabled(false)
                .when().get("/api/v1/jobs/" + id)
                .then().statusCode(400)
                .body(not(containsString("script")));
    }

    @Test
    void oversizedBodyIsRejected() {
        json().body("{\"files\":{\"main.rs\":\"" + "a".repeat(300_000) + "\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(413);
    }

    // --- Response headers ---

    @Test
    void pageHasSecurityHeaders() {
        given().when().get("/")
                .then().statusCode(200)
                .header("Content-Security-Policy", containsString("script-src 'self'"))
                .header("Content-Security-Policy", containsString("frame-ancestors 'none'"))
                .header("Content-Security-Policy", not(containsString("unsafe-inline")))
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Frame-Options", "DENY")
                .header("Referrer-Policy", "no-referrer");
    }

    @Test
    void apiResponsesAreNotCached() {
        given().when().get("/api/v1/jobs/00000000-0000-0000-0000-000000000000")
                .then().header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff");
    }
}
