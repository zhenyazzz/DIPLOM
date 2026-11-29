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
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class FileClient {

    private final FileTransferServiceGrpc.FileTransferServiceBlockingStub files;

    public FileClient(@Qualifier("fts") io.grpc.ManagedChannel ftsChannel) {
        this.files = FileTransferServiceGrpc.newBlockingStub(ftsChannel);
    }

    public FileMetadata upload(
            String bucket, String originalName, String contentType, byte[] content, String ownerId) {
        return stub().upload(UploadFileRequest.newBuilder()
                .setBucket(bucket)
                .setOriginalName(originalName)
                .setContentType(contentType)
                .setContent(ByteString.copyFrom(content))
                .setOwnerId(ownerId)
                .build());
    }

    public FileMetadata metadata(String fileId) {
        return stub().getMetadata(FileId.newBuilder().setId(fileId).build());
    }

    public FileContent download(String fileId) {
        return stub().download(FileId.newBuilder().setId(fileId).build());
    }

    public DownloadUrl downloadUrl(String fileId) {
        return stub().createDownloadUrl(FileId.newBuilder().setId(fileId).build());
    }

    public DeleteFileResponse delete(String fileId, String actorId, boolean admin) {
        return stub().delete(DeleteFileRequest.newBuilder()
                .setId(fileId)
                .setActorId(actorId)
                .setAdmin(admin)
                .build());
    }

    private FileTransferServiceGrpc.FileTransferServiceBlockingStub stub() {
        return files.withDeadlineAfter(30, TimeUnit.SECONDS);
    }
}
