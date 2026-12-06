package com.portfolio.finance.integration;

import com.google.protobuf.ByteString;
import com.portfolio.contracts.fts.FileContent;
import com.portfolio.contracts.fts.FileId;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.contracts.fts.FileTransferServiceGrpc;
import com.portfolio.contracts.fts.UploadFileRequest;
import com.portfolio.contracts.support.GrpcRetry;
import com.portfolio.finance.error.FinanceException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FtsFileClient {

    private final FileTransferServiceGrpc.FileTransferServiceBlockingStub files;

    public FileMetadata upload(
            String bucket, String originalName, String contentType, byte[] content, String ownerId) {
        try {
            return GrpcRetry.call(() -> stub().upload(UploadFileRequest.newBuilder()
                    .setBucket(bucket)
                    .setOriginalName(originalName)
                    .setContentType(contentType)
                    .setContent(ByteString.copyFrom(content))
                    .setOwnerId(ownerId)
                    .build()));
        } catch (StatusRuntimeException ex) {
            throw map(ex);
        }
    }

    public FileContent download(String fileId) {
        try {
            return GrpcRetry.call(() -> stub().download(FileId.newBuilder().setId(fileId).build()));
        } catch (StatusRuntimeException ex) {
            throw map(ex);
        }
    }

    private FileTransferServiceGrpc.FileTransferServiceBlockingStub stub() {
        return files.withDeadlineAfter(30, TimeUnit.SECONDS);
    }

    private static FinanceException map(StatusRuntimeException ex) {
        Status.Code code = ex.getStatus().getCode();
        if (code == Status.Code.NOT_FOUND) {
            return FinanceException.fileNotFound();
        }
        if (code == Status.Code.UNAVAILABLE || code == Status.Code.DEADLINE_EXCEEDED) {
            return FinanceException.storageUnavailable();
        }
        String description = ex.getStatus().getDescription();
        if (code == Status.Code.INVALID_ARGUMENT && description != null && !description.isBlank()) {
            String errorCode = description.contains(":")
                    ? description.substring(0, description.indexOf(':')).trim()
                    : "BAD_REQUEST";
            return new FinanceException(org.springframework.http.HttpStatus.BAD_REQUEST, errorCode, description);
        }
        return FinanceException.storageUnavailable();
    }
}
