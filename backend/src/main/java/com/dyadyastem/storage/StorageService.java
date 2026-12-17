package com.dyadyastem.storage;

import java.io.InputStream;
import java.net.URL;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.dyadyastem.config.AppProperties;
import com.dyadyastem.domain.StemType;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Service
public class StorageService {

    private static final String MP3 = "audio/mpeg";

    private final S3Client s3;
    private final S3Presigner presigner;
    private final AppProperties.S3 config;

    public StorageService(S3Client s3, S3Presigner presigner, AppProperties properties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.config = properties.s3();
    }

    public static String sourceKey(UUID projectId) {
        return "sources/" + projectId + ".mp3";
    }

    public static String mediaSourceKey(UUID projectId) {
        return "sources/" + projectId + ".media";
    }

    public static String stemsPrefix(UUID projectId) {
        return "stems/" + projectId + "/";
    }

    public static String stemKey(UUID projectId, StemType stem) {
        return stemsPrefix(projectId) + stem.code() + ".mp3";
    }

    public void putMp3(String key, InputStream content, long length) {
        put(key, content, length, MP3);
    }

    public void putMedia(String key, InputStream content, long length) {
        put(key, content, length, "application/octet-stream");
    }

    private void put(String key, InputStream content, long length, String contentType) {
        s3.putObject(b -> b.bucket(config.bucket()).key(key).contentType(contentType),
                RequestBody.fromInputStream(content, length));
    }

    public URL presignGet(String key) {
        return presigner.presignGetObject(b -> b
                .signatureDuration(config.presignTtl())
                .getObjectRequest(r -> r.bucket(config.bucket()).key(key)))
                .url();
    }

    public void delete(String key) {
        s3.deleteObject(b -> b.bucket(config.bucket()).key(key));
    }

    public void deletePrefix(String prefix) {
        s3.listObjectsV2Paginator(b -> b.bucket(config.bucket()).prefix(prefix))
                .contents()
                .stream()
                .map(S3Object::key)
                .forEach(this::delete);
    }
}
