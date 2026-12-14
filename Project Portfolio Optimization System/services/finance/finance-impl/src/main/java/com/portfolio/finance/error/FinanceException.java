package com.portfolio.finance.error;

import java.util.UUID;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class FinanceException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public FinanceException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static FinanceException emptyFile() {
        return new FinanceException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "Uploaded file is empty");
    }

    public static FinanceException unsupportedMedia(String contentType) {
        return new FinanceException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "CONTENT_TYPE_NOT_ALLOWED",
                "Import file must be CSV or XLSX, got '" + contentType + "'");
    }

    public static FinanceException uploadReadFailed() {
        return new FinanceException(HttpStatus.BAD_REQUEST, "UPLOAD_READ_FAILED", "Failed to read uploaded content");
    }

    public static FinanceException importNotFound(UUID id) {
        return new FinanceException(HttpStatus.NOT_FOUND, "IMPORT_NOT_FOUND", "Import session not found: " + id);
    }

    public static FinanceException snapshotNotFound(UUID id) {
        return new FinanceException(HttpStatus.NOT_FOUND, "SNAPSHOT_NOT_FOUND", "Financial snapshot not found: " + id);
    }

    public static FinanceException notPublishable(String status) {
        return new FinanceException(
                HttpStatus.CONFLICT,
                "IMPORT_NOT_PUBLISHABLE",
                "Import session cannot be published from status " + status);
    }

    public static FinanceException invalidDiscountRate() {
        return new FinanceException(
                HttpStatus.BAD_REQUEST,
                "INVALID_DISCOUNT_RATE",
                "Discount rate must be greater than -1");
    }

    public static FinanceException fileMismatch() {
        return new FinanceException(
                HttpStatus.CONFLICT,
                "SNAPSHOT_FILE_MISMATCH",
                "Stored file hash does not match the import session");
    }

    public static FinanceException fileNotFound() {
        return new FinanceException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Import file is missing in storage");
    }

    public static FinanceException storageUnavailable() {
        return new FinanceException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_UNAVAILABLE", "File storage is unavailable");
    }
}
