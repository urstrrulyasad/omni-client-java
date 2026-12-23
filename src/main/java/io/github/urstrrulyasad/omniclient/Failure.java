package io.github.urstrrulyasad.omniclient;

public enum Failure {
    NONE, HTTP_STATUS, GRPC_STATUS, INVALID_REQUEST, BLOCKED_TARGET,
    TOO_LARGE, DECODE, TIMEOUT, IO, UNSUPPORTED, OVERLOADED
}
