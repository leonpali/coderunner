package com.coderunner.api;

import com.coderunner.executor.CodeExecutor;
import com.coderunner.model.RunResult;
import com.coderunner.model.RunStatus;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class RunResourceTest {

    @InjectMock
    CodeExecutor executor;

    @Test
    void returnsExecutorResult() {
        Mockito.when(executor.execute(Mockito.any()))
                .thenReturn(new RunResult(RunStatus.SUCCESS, 0, "Hello, world!\n", "", 42));

        given().contentType(ContentType.JSON)
                .body("{\"code\":\"fn main() { println!(\\\"Hello, world!\\\"); }\"}")
                .when().post("/api/v1/run")
                .then().statusCode(200)
                .body("status", equalTo("SUCCESS"))
                .body("stdout", equalTo("Hello, world!\n"));
    }

    /** Failed runs are a valid result for the caller, not an HTTP error. */
    @ParameterizedTest(name = "{0} / exit {1}")
    @CsvSource(nullValues = "null", value = {
            "SUCCESS,        0",
            "COMPILE_ERROR,  100",
            "RUNTIME_ERROR,  101",
            "RUNTIME_ERROR,  137",
            "TIMEOUT,        124",
            "TIMEOUT,        null",
            "INTERNAL_ERROR, null"
    })
    void returnsEveryOutcomeAsOk(RunStatus status, Integer exitCode) {
        Mockito.when(executor.execute(Mockito.any()))
                .thenReturn(new RunResult(status, exitCode, "", "", 1));

        given().contentType(ContentType.JSON)
                .body("{\"code\":\"fn main() {}\"}")
                .when().post("/api/v1/run")
                .then().statusCode(200)
                .body("status", equalTo(status.name()))
                .body("exitCode", equalTo(exitCode));
    }

    @Test
    void rejectsEmptyCode() {
        given().contentType(ContentType.JSON)
                .body("{\"code\":\"\"}")
                .when().post("/api/v1/run")
                .then().statusCode(400);
    }
}
