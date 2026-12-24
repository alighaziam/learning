package io.prouzal.app.media;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.InputStreamResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

@Component
@ConditionalOnProperty(name = "prouzal.media.storage", havingValue = "s3")
public class S3LessonMediaStorage implements LessonMediaStorage {
    private final S3Client client;
    private final String bucket;
    private final String prefix;

    public S3LessonMediaStorage(S3Client client,
            @org.springframework.beans.factory.annotation.Value("${prouzal.media.s3.bucket}") String bucket,
            @org.springframework.beans.factory.annotation.Value("${prouzal.media.s3.prefix:lessons}") String prefix) {
        this.client = client;
        this.bucket = bucket;
        this.prefix = prefix == null || prefix.isBlank() ? "" : prefix.replaceAll("^/+|/+$", "") + "/";
    }

    @Override
    public List<MediaObject> list(String courseId, String lessonId) {
        String keyPrefix = keyPrefix(courseId, lessonId);
        return client.listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(bucket).prefix(keyPrefix).build())
                .contents().stream()
                .filter(object -> object.key().substring(keyPrefix.length()).matches(
                        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webm|awebm|mp4)"))
                .map(object -> describe(object, keyPrefix)).toList();
    }

    @Override
    public void store(String courseId, String lessonId, String name, MultipartFile file) throws IOException {
        String key = keyPrefix(courseId, lessonId) + name;
        try (var input = file.getInputStream()) {
            client.putObject(PutObjectRequest.builder().bucket(bucket).key(key)
                    .contentType(LessonMediaTypes.contentType(name))
                    .contentLength(file.getSize())
                    .metadata(java.util.Map.of("upload-source", "prouzal-admin")).build(),
                    RequestBody.fromInputStream(input, file.getSize()));
        }
    }

    @Override
    public MediaContent read(String courseId, String lessonId, String name) throws IOException {
        try {
            ResponseInputStream<software.amazon.awssdk.services.s3.model.GetObjectResponse> response =
                    client.getObject(GetObjectRequest.builder().bucket(bucket).key(keyPrefix(courseId, lessonId) + name).build());
            long size = response.response().contentLength() == null ? -1 : response.response().contentLength();
            return new MediaContent(new InputStreamResource(response), size, LessonMediaTypes.contentType(name));
        } catch (NoSuchKeyException exception) {
            throw new java.nio.file.NoSuchFileException(name);
        }
    }

    private String keyPrefix(String courseId, String lessonId) {
        return prefix + courseId + "/" + lessonId + "/";
    }

    private MediaObject describe(S3Object object, String keyPrefix) {
        String name = object.key().substring(keyPrefix.length());
        return new MediaObject(name, LessonMediaTypes.contentType(name), object.size(),
                object.lastModified() == null ? Instant.EPOCH : object.lastModified());
    }
}
