package com.coderunner.api;

import com.coderunner.executor.CodeExecutor;
import com.coderunner.model.Language;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@QuarkusTest
class JobResourceTest {

    @InjectMock
    CodeExecutor executor;

    @Test
    void submitReturnsJobIdAndResultBecomesAvailable() {
        Mockito.when(executor.execute(Mockito.any()))
                .thenReturn(new RunResult(RunStatus.RUNTIME_ERROR, 101, "partial\n", "panicked\n", 1234));

        String id = given().contentType(ContentType.JSON)
                .body("{\"files\":{\"hello.rs\":\"fn main() {}\"},\"stdin\":\"input\"}")
                .when().post("/api/v1/jobs")
                .then().statusCode(202)
                .body("id", notNullValue())
                .body("state", equalTo("QUEUED"))
                .body("result", nullValue())
                .extract().path("id");

        awaitFinished(id)
                .body("id", equalTo(id))
                .body("submittedAt", notNullValue())
                .body("finishedAt", notNullValue())
                .body("result.status", equalTo("RUNTIME_ERROR"))
                .body("result.exitCode", equalTo(101))
                .body("result.stdout", equalTo("partial\n"))
                .body("result.stderr", equalTo("panicked\n"))
                .body("result.durationMs", equalTo(1234));
    }

    @Test
    void locationHeaderPointsToJob() {
        Mockito.when(executor.execute(Mockito.any())).thenReturn(new RunResult(RunStatus.SUCCESS, 0, "", "", 1));

        var response = given().contentType(ContentType.JSON)
                .body("{\"files\":{\"main.rs\":\"fn main() {}\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(202).extract();

        assertTrue(response.header("Location").endsWith("/api/v1/jobs/" + response.path("id")));
    }

    @Test
    void modulesAndStdinAreForwardedToExecutor() {
        Mockito.when(executor.execute(Mockito.any())).thenReturn(new RunResult(RunStatus.SUCCESS, 0, "", "", 1));

        String id = given().contentType(ContentType.JSON)
                .body("{\"files\":{\"main.rs\":\"mod greet; fn main() {}\",\"greet.rs\":\"pub fn hi() {}\"},"
                        + "\"stdin\":\"abc\"}")
                .when().post("/api/v1/jobs")
                .then().statusCode(202).extract().path("id");
        awaitFinished(id);

        ArgumentCaptor<RunRequest> captor = ArgumentCaptor.forClass(RunRequest.class);
        Mockito.verify(executor).execute(captor.capture());
        assertEquals("mod greet; fn main() {}", captor.getValue().code());
        assertEquals("abc", captor.getValue().stdin());
        assertEquals(Map.of("greet.rs", "pub fn hi() {}"), captor.getValue().modules());
        assertEquals(Language.RUST, captor.getValue().language());
    }

    @Test
    void explicitLanguageIsForwardedToExecutor() {
        Mockito.when(executor.execute(Mockito.any())).thenReturn(new RunResult(RunStatus.SUCCESS, 0, "", "", 1));

        String id = given().contentType(ContentType.JSON)
                .body("{\"language\":\"rust\",\"files\":{\"main.rs\":\"fn main() {}\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(202).extract().path("id");
        awaitFinished(id);

        ArgumentCaptor<RunRequest> captor = ArgumentCaptor.forClass(RunRequest.class);
        Mockito.verify(executor).execute(captor.capture());
        assertEquals(Language.RUST, captor.getValue().language());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"cobol\"", "\"Rust\"", "\"RUST\"", "\"\"", "1", "null"})
    void unknownOrMalformedLanguageIsRejected(String value) {
        var response = given().contentType(ContentType.JSON)
                .body("{\"language\":" + value + ",\"files\":{\"main.rs\":\"fn main() {}\"}}")
                .when().post("/api/v1/jobs")
                .then();
        if (value.equals("null")) {
            response.statusCode(202); // same as omitting it
        } else {
            response.statusCode(400);
            Mockito.verifyNoInteractions(executor);
        }
    }

    @Test
    void languagesAreListed() {
        given().when().get("/api/v1/languages")
                .then().statusCode(200)
                .body("id", hasItem("rust"))
                .body("find { it.id == 'rust' }.name", equalTo("Rust"))
                .body("find { it.id == 'rust' }.entryFile", equalTo("main.rs"))
                .body("find { it.id == 'rust' }.extensions", equalTo(List.of(".rs")));
    }

    @Test
    void executorExceptionBecomesInternalError() {
        Mockito.when(executor.execute(Mockito.any())).thenThrow(new IllegalStateException("boom"));

        String id = given().contentType(ContentType.JSON)
                .body("{\"files\":{\"main.rs\":\"fn main() {}\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(202).extract().path("id");

        awaitFinished(id)
                .body("result.status", equalTo("INTERNAL_ERROR"))
                .body("result.exitCode", nullValue())
                .body("result.stderr", equalTo("Internal error, see server logs"));
    }

    @Test
    void severalFilesWithoutMainRsAreRejected() {
        given().contentType(ContentType.JSON)
                .body("{\"files\":{\"a.rs\":\"\",\"b.rs\":\"\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400)
                .body("error", containsString("main.rs"));
    }

    @Test
    void nonRustFileIsRejected() {
        given().contentType(ContentType.JSON)
                .body("{\"files\":{\"notes.txt\":\"hi\"}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400)
                .body("error", containsString("notes.txt"));
    }

    @Test
    void emptyUploadIsRejected() {
        given().contentType(ContentType.JSON)
                .body("{\"files\":{}}")
                .when().post("/api/v1/jobs")
                .then().statusCode(400);
    }

    @Test
    void unknownJobIsNotFound() {
        given().when().get("/api/v1/jobs/00000000-0000-0000-0000-000000000000")
                .then().statusCode(404)
                .body("error", equalTo("Unknown or expired job"));
    }

    @Test
    void frontendIsServed() {
        given().when().get("/")
                .then().statusCode(200)
                .contentType(containsString("text/html"))
                .body(containsString("Coderunner"));
    }

    private static ValidatableResponse awaitFinished(String id) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            ValidatableResponse response = given().when().get("/api/v1/jobs/" + id).then().statusCode(200);
            if ("FINISHED".equals(response.extract().path("state"))) {
                return response;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                fail("interrupted");
            }
        }
        return fail("job " + id + " did not finish");
    }
}
