package com.portfolio.fts.grpc;

import com.portfolio.contracts.fts.DeleteFileRequest;
import com.portfolio.contracts.fts.DeleteFileResponse;
import com.portfolio.contracts.fts.DownloadUrl;
import com.portfolio.contracts.fts.FileContent;
import com.portfolio.contracts.fts.FileId;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.contracts.fts.FileTransferServiceGrpc;
import com.portfolio.contracts.fts.UploadFileRequest;
import com.portfolio.fts.api.DownloadUrlResponse;
import com.portfolio.fts.api.FileBucket;
import com.portfolio.fts.api.FileResponse;
import com.portfolio.fts.error.FtsException;
import com.portfolio.fts.file.FileService;
import com.google.protobuf.ByteString;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class FileTransferGrpcService extends FileTransferServiceGrpc.FileTransferServiceImplBase {

    private final FileService files;

    public FileTransferGrpcService(FileService files) {
        this.files = files;
    }

    @Override
    public void upload(UploadFileRequest request, StreamObserver<FileMetadata> responseObserver) {
        try {
            FileResponse saved = files.uploadBytes(
                    bucket(request.getBucket()),
                    request.getOriginalName(),
                    request.getContentType(),
                    request.getContent().toByteArray(),
                    uuid(request.getOwnerId()));
            responseObserver.onNext(metadata(saved));
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            responseObserver.onError(toStatus(ex));
        }
    }

    @Override
    public void getMetadata(FileId request, StreamObserver<FileMetadata> responseObserver) {
        try {
            responseObserver.onNext(metadata(files.getMetadata(uuid(request.getId()))));
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            responseObserver.onError(toStatus(ex));
        }
    }

    @Override
    public void download(FileId request, StreamObserver<FileContent> responseObserver) {
        try {
            com.portfolio.fts.file.FileContent opened = files.openContent(uuid(request.getId()));
            byte[] bytes;
            try (InputStream stream = opened.stream()) {
                bytes = stream.readAllBytes();
            }
            responseObserver.onNext(FileContent.newBuilder()
                    .setMetadata(metadata(opened.metadata()))
                    .setContent(ByteString.copyFrom(bytes))
                    .build());
            responseObserver.onCompleted();
        } catch (IOException ex) {
            responseObserver.onError(Status.INTERNAL.withDescription("UPLOAD_READ_FAILED").asRuntimeException());
        } catch (RuntimeException ex) {
            responseObserver.onError(toStatus(ex));
        }
    }

    @Override
    public void createDownloadUrl(FileId request, StreamObserver<DownloadUrl> responseObserver) {
        try {
            DownloadUrlResponse url = files.createDownloadUrl(uuid(request.getId()));
            responseObserver.onNext(DownloadUrl.newBuilder()
                    .setUrl(url.url().toString())
                    .setExpiresAt(url.expiresAt().toString())
                    .build());
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            responseObserver.onError(toStatus(ex));
        }
    }

    @Override
    public void delete(DeleteFileRequest request, StreamObserver<DeleteFileResponse> responseObserver) {
        try {
            files.delete(uuid(request.getId()), uuid(request.getActorId()), request.getAdmin());
            responseObserver.onNext(DeleteFileResponse.getDefaultInstance());
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            responseObserver.onError(toStatus(ex));
        }
    }

    private static FileMetadata metadata(FileResponse file) {
        return FileMetadata.newBuilder()
                .setId(file.id().toString())
                .setBucket(file.bucket().name())
                .setOriginalName(file.originalName())
                .setContentType(file.contentType())
                .setSize(file.size())
                .setSha256(file.sha256())
                .setOwnerId(file.ownerId().toString())
                .setCreatedAt(file.createdAt() == null ? "" : file.createdAt().toString())
                .build();
    }

    private static FileBucket bucket(String raw) {
        try {
            return FileBucket.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw Status.INVALID_ARGUMENT.withDescription("UNKNOWN_BUCKET").asRuntimeException();
        }
    }

    private static UUID uuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw Status.INVALID_ARGUMENT.withDescription("BAD_ID").asRuntimeException();
        }
    }

    private static Throwable toStatus(RuntimeException ex) {
        if (ex instanceof io.grpc.StatusRuntimeException status) {
            return status;
        }
        if (ex instanceof FtsException fts) {
            Status status = switch (fts.getStatus()) {
                case NOT_FOUND -> Status.NOT_FOUND;
                case FORBIDDEN -> Status.PERMISSION_DENIED;
                default -> Status.INVALID_ARGUMENT;
            };
            return status.withDescription(fts.getCode() + ": " + fts.getMessage()).asRuntimeException();
        }
        return Status.INTERNAL.withDescription(ex.getMessage()).asRuntimeException();
    }
}
