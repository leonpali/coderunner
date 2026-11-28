package com.coderunner.api;

import com.coderunner.executor.CodeExecutor;
import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;
import io.smallrye.common.annotation.Blocking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/run")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class RunResource {

    private final CodeExecutor executor;

    public RunResource(CodeExecutor executor) {
        this.executor = executor;
    }

    @POST
    @Blocking
    public RunResult run(@NotNull @Valid RunRequest request) {
        return executor.execute(request);
    }
}
