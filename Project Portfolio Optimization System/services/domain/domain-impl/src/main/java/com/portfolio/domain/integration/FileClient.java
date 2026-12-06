package com.portfolio.domain.integration;

import com.google.protobuf.ByteString;
import com.portfolio.contracts.fts.DeleteFileRequest;
import com.portfolio.contracts.fts.DeleteFileResponse;
import com.portfolio.contracts.fts.DownloadUrl;
import com.portfolio.contracts.fts.FileContent;
import com.portfolio.contracts.fts.FileId;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.contracts.fts.FileTransferServiceGrpc;
import com.portfolio.contracts.fts.UploadFileRequest;
import com.portfolio.contracts.support.GrpcRetry;
import com.portfolio.domain.error.IntegrationExceptions;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FileClient {

    private final FileTransferServiceGrpc.FileTransferServiceBlockingStub files;

    public FileMetadata upload(
            String bucket, String originalName, String contentType, byte[] content, String ownerId) {
        return invoke(() -> stub().upload(UploadFileRequest.newBuilder()
                .setBucket(bucket)
                .setOriginalName(originalName)
                .setContentType(contentType)
                .setContent(ByteString.copyFrom(content))
                .setOwnerId(ownerId)
                .build()));
    }

    public FileMetadata metadata(String fileId) {
        return invoke(() -> stub().getMetadata(FileId.newBuilder().setId(fileId).build()));
    }

    public FileContent download(String fileId) {
        return invoke(() -> stub().download(FileId.newBuilder().setId(fileId).build()));
    }

    public DownloadUrl downloadUrl(String fileId) {
        return invoke(() -> stub().createDownloadUrl(FileId.newBuilder().setId(fileId).build()));
    }

    public DeleteFileResponse delete(String fileId, String actorId, boolean admin) {
        return invoke(() -> stub().delete(DeleteFileRequest.newBuilder()
                .setId(fileId)
                .setActorId(actorId)
                .setAdmin(admin)
                .build()));
    }

    private <T> T invoke(java.util.function.Supplier<T> call) {
        try {
            return GrpcRetry.call(call);
        } catch (StatusRuntimeException ex) {
            throw IntegrationExceptions.fromFts(ex);
        }
    }

    private FileTransferServiceGrpc.FileTransferServiceBlockingStub stub() {
        return files.withDeadlineAfter(30, TimeUnit.SECONDS);
    }
}
