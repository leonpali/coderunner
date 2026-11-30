package com.coderunner.security;

import com.coderunner.config.RunnerConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Rejects state-changing requests that a browser sent on behalf of another site.
 * <p>
 * Browsers attach {@code Sec-Fetch-Site} and {@code Origin} to cross-site requests, and a page can't forge them.
 * Requests without either header (curl, other services) are not CSRF-capable and pass through. Combined with
 * {@code @Consumes(APPLICATION_JSON)}, which forces a CORS preflight that Quarkus doesn't answer, this blocks
 * cross-site form posts and fetches.
 * <p>
 * Behind a reverse proxy that rewrites {@code Host}, list the public origin in
 * {@code coderunner.security.allowed-origins}.
 */
@ApplicationScoped
public class CsrfFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> TRUSTED_FETCH_SITES = Set.of("same-origin", "none");

    private final List<String> allowedOrigins;

    public CsrfFilter(RunnerConfig config) {
        this.allowedOrigins = config.security().allowedOrigins().orElse(List.of()).stream()
                .map(o -> o.toLowerCase(Locale.ROOT))
                .toList();
    }

    /** @return a 403 response to abort the request, or null to let it through */
    @ServerRequestFilter
    public Response filter(ContainerRequestContext request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return null;
        }
        String origin = request.getHeaderString("Origin");
        if (origin != null) {
            return isTrustedOrigin(origin, request.getHeaderString(HttpHeaders.HOST)) ? null : forbidden();
        }
        String fetchSite = request.getHeaderString("Sec-Fetch-Site");
        return fetchSite == null || TRUSTED_FETCH_SITES.contains(fetchSite) ? null : forbidden();
    }

    private boolean isTrustedOrigin(String origin, String host) {
        String normalized = origin.toLowerCase(Locale.ROOT);
        if (allowedOrigins.contains(normalized)) {
            return true;
        }
        try {
            URI uri = URI.create(normalized);
            if (uri.getHost() == null || host == null) {
                return false;
            }
            String authority = uri.getPort() == -1 ? uri.getHost() : uri.getHost() + ":" + uri.getPort();
            return authority.equals(host.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static Response forbidden() {
        return Response.status(Response.Status.FORBIDDEN)
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(Map.of("error", "Cross-site requests are not allowed"))
                .build();
    }
}
