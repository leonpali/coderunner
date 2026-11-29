package com.coderunner.api;

import com.coderunner.jobs.JobService;
import com.coderunner.model.Job;
import com.coderunner.model.JobSubmission;
import com.coderunner.model.RunRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.core.Context;

import java.util.Optional;

@Path("/api/v1/jobs")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class JobResource {

    public record Error(String error) {
    }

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
            return Response.status(Response.Status.BAD_REQUEST).entity(new Error(e.getMessage())).build();
        }
        Optional<Job> job = jobs.submit(request);
        if (job.isEmpty()) {
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity(new Error("Too many queued jobs, try again later")).build();
        }
        return Response.accepted(job.get())
                .location(uri.getAbsolutePathBuilder().path(job.get().id()).build())
                .build();
    }

    @GET
    @Path("/{id}")
    public Response get(@PathParam("id") String id) {
        return jobs.find(id)
                .map(job -> Response.ok(job).build())
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND)
                        .entity(new Error("Unknown or expired job " + id)).build());
    }
}
