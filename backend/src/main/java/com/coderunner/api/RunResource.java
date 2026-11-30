package com.coderunner.api;

import com.coderunner.jobs.JobService;
import com.coderunner.model.RunRequest;
import io.smallrye.common.annotation.Blocking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/v1/run")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class RunResource {

    private final JobService jobs;

    public RunResource(JobService jobs) {
        this.jobs = jobs;
    }

    /** Goes through the job queue so synchronous callers share its concurrency and queue limits. */
    @POST
    @Blocking
    public Response run(@NotNull @Valid RunRequest request) {
        return jobs.submit(request)
                .map(submitted -> Response.ok(submitted.completion().join()).build())
                .orElseGet(ApiError::queueFull);
    }
}
