package com.portfolio.fts.storage;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;


public interface ObjectStorage {

    void ensureBucket(String bucket);

    void put(String bucket, String objectKey, InputStream content, long size, String contentType);

    void delete(String bucket, String objectKey);

    InputStream get(String bucket, String objectKey);

    URI presignedDownloadUrl(String bucket, String objectKey, String downloadName, Duration ttl);
}
