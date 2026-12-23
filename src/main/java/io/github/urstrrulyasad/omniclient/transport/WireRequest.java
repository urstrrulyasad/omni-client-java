package io.github.urstrrulyasad.omniclient.transport;

import org.springframework.http.HttpMethod;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public record WireRequest(HttpMethod method, URI uri, Map<String, List<String>> headers,
                          byte[] body, Duration timeout, int maxResponseBytes) {}
