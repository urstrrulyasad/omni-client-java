package io.github.urstrrulyasad.omniclient;

import java.util.List;
import java.util.Map;

/** Native status codes are never confused with synthetic or mapped codes. */
public record OmniResponse<R>(String transport, Integer httpStatus, Integer grpcCode,
        Integer equivalentHttpStatus, R body, byte[] rawBody,
        Map<String, List<String>> headers, Failure failure, long requestBytes) {
    public OmniResponse {
        rawBody = rawBody == null ? new byte[0] : rawBody.clone();
        headers = Headers.copy(headers);
    }
    @Override public byte[] rawBody() { return rawBody.clone(); }
    /** Avoid accidental payload, credential and response-header disclosure in default logging. */
    @Override public String toString() {
        return "OmniResponse[transport=" + transport + ", httpStatus=" + httpStatus
                + ", grpcCode=" + grpcCode + ", failure=" + failure + ", requestBytes=" + requestBytes + "]";
    }
    public boolean successful() { return failure == Failure.NONE; }
}
