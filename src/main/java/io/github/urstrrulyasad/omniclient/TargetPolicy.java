package io.github.urstrrulyasad.omniclient;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Trusted, explicit origin allowlist. Not a substitute for network-level egress controls. */
public final class TargetPolicy {
    private final Set<String> origins;
    private final boolean allowHttp;
    TargetPolicy(OmniProperties p) {
        allowHttp = p.isAllowHttp();
        origins = p.getAllowedOrigins().stream().map(URI::create).map(u -> {
            if (u.getRawQuery() != null || (u.getRawPath() != null
                    && !u.getRawPath().isEmpty() && !u.getRawPath().equals("/")))
                throw new IllegalArgumentException("Expected origin, not endpoint");
            return origin(u);
        }).collect(Collectors.toUnmodifiableSet());
    }
    private String origin(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || uri.getPort() > 65535 || uri.getPort() == 0 ||
                !("https".equalsIgnoreCase(scheme) || (allowHttp && "http".equalsIgnoreCase(scheme))))
            throw new IllegalArgumentException("Invalid or prohibited target");
        return scheme.toLowerCase(Locale.ROOT) + "://" + uri.getHost().toLowerCase(Locale.ROOT) + ":" +
                (uri.getPort() == -1 ? ("https".equalsIgnoreCase(scheme) ? 443 : 80) : uri.getPort());
    }
    public boolean allows(URI uri) {
        try { return origins.contains(origin(uri)); } catch (IllegalArgumentException ex) { return false; }
    }
}
