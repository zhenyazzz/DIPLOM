package com.portfolio.domain.error;

import com.portfolio.contracts.support.GrpcErrors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.springframework.http.HttpStatus;

public final class IntegrationExceptions {

    private IntegrationExceptions() {}

    public static DomainException fromCalc(StatusRuntimeException ex) {
        return map(ex, "CALC_UNAVAILABLE", "CALC_TIMEOUT", "Calc request failed");
    }

    public static DomainException fromFinance(StatusRuntimeException ex) {
        return map(ex, "FINANCE_UNAVAILABLE", "FINANCE_TIMEOUT", "Finance request failed");
    }

    public static DomainException fromFts(StatusRuntimeException ex) {
        return map(ex, "FTS_UNAVAILABLE", "FTS_TIMEOUT", "File storage request failed");
    }

    private static DomainException map(
            StatusRuntimeException ex, String unavailableCode, String timeoutCode, String fallbackMessage) {
        Status.Code code = GrpcErrors.code(ex);
        String description = GrpcErrors.description(ex);
        if (GrpcErrors.isInvalidArgument(code)) {
            String rejectedCode = unavailableCode.startsWith("CALC") ? "CALC_REJECTED" : "UPSTREAM_REJECTED";
            return new DomainException(
                    HttpStatus.BAD_REQUEST,
                    rejectedCode,
                    description.isBlank() ? "Upstream rejected the request" : description);
        }
        if (GrpcErrors.isNotFound(code)) {
            return new DomainException(
                    HttpStatus.NOT_FOUND,
                    "NOT_FOUND",
                    description.isBlank() ? "Upstream resource not found" : description);
        }
        if (GrpcErrors.isTimeout(code)) {
            return new DomainException(
                    HttpStatus.GATEWAY_TIMEOUT,
                    timeoutCode,
                    description.isBlank() ? fallbackMessage : description);
        }
        return new DomainException(
                HttpStatus.BAD_GATEWAY,
                unavailableCode,
                description.isBlank() ? fallbackMessage : description);
    }
}
