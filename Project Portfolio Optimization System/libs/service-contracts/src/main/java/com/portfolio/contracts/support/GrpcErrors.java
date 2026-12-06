package com.portfolio.contracts.support;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;

public final class GrpcErrors {

    private GrpcErrors() {}

    public static boolean isTransient(Status.Code code) {
        return code == Status.Code.UNAVAILABLE
                || code == Status.Code.DEADLINE_EXCEEDED
                || code == Status.Code.RESOURCE_EXHAUSTED;
    }

    public static boolean isTimeout(Status.Code code) {
        return code == Status.Code.DEADLINE_EXCEEDED;
    }

    public static boolean isNotFound(Status.Code code) {
        return code == Status.Code.NOT_FOUND;
    }

    public static boolean isInvalidArgument(Status.Code code) {
        return code == Status.Code.INVALID_ARGUMENT;
    }

    public static Status.Code code(StatusRuntimeException ex) {
        return ex.getStatus().getCode();
    }

    public static String description(StatusRuntimeException ex) {
        String description = ex.getStatus().getDescription();
        return description == null ? "" : description.trim();
    }
}
