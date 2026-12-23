package io.github.urstrrulyasad.omniclient.transport;

/** Extension point; adapters must honour limits, redirects, timeouts and no replay by default. */
public interface HttpTransport {
    String id();
    WireResponse exchange(WireRequest request) throws Exception;
}
