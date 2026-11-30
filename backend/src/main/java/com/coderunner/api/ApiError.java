package com.coderunner.api;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

public record ApiError(String error) {

    static Response response(Response.Status status, String message) {
        return Response.status(status).type(MediaType.APPLICATION_JSON_TYPE).entity(new ApiError(message)).build();
    }

    static Response queueFull() {
        return response(Response.Status.SERVICE_UNAVAILABLE, "Too many queued jobs, try again later");
    }
}
