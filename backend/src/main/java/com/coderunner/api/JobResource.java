package com.coderunner.api;

import com.coderunner.jobs.JobService;
import com.coderunner.model.JobSubmission;
import com.coderunner.model.RunRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("/api/v1/jobs")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class JobResource {

    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final JobService jobs;

    public JobResource(JobService jobs) {
        this.jobs = jobs;
    }

    @POST
    public Response submit(@NotNull @Valid JobSubmission submission, @Context UriInfo uri) {
        RunRequest request;
        try {
            request = submission.toRunRequest();
        } catch (IllegalArgumentException e) {
            return ApiError.response(Response.Status.BAD_REQUEST, e.getMessage());
        }
        return jobs.submit(request)
                .map(submitted -> Response.accepted(submitted.job())
                        .location(uri.getAbsolutePathBuilder().path(submitted.job().id()).build())
                        .build())
                .orElseGet(ApiError::queueFull);
    }

    @GET
    @Path("/{id}")
    public Response get(@PathParam("id") @Pattern(regexp = UUID, message = "must be a job ID") String id) {
        return jobs.find(id)
                .map(job -> Response.ok(job).build())
                .orElseGet(() -> ApiError.response(Response.Status.NOT_FOUND, "Unknown or expired job"));
    }
}
