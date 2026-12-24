package io.prouzal.app.media;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.ByteArrayInputStream;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class S3LessonMediaStorageTest {
    @Test
    void storesObjectsInLessonScopedPrivateKeys() throws Exception {
        S3Client client = mock(S3Client.class);
        var storage = new S3LessonMediaStorage(client, "private-media", "lessons");
        String courseId = UUID.randomUUID().toString();
        String lessonId = UUID.randomUUID().toString();
        String name = UUID.randomUUID() + ".png";
        byte[] bytes = {(byte)137, 80, 78, 71, 13, 10, 26, 10};
        var file = new MockMultipartFile("file", "image.png", "image/png", bytes);

        storage.store(courseId, lessonId, name, file);

        var request = org.mockito.ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(request.capture(), any(software.amazon.awssdk.core.sync.RequestBody.class));
        assertThat(request.getValue().bucket()).isEqualTo("private-media");
        assertThat(request.getValue().key()).isEqualTo("lessons/" + courseId + "/" + lessonId + "/" + name);
        assertThat(request.getValue().contentType()).isEqualTo("image/png");
        assertThat(request.getValue().acl()).isNull();
    }

    @Test
    void streamsObjectsWithoutExposingBucketUrls() throws Exception {
        S3Client client = mock(S3Client.class);
        var storage = new S3LessonMediaStorage(client, "private-media", "lessons");
        byte[] bytes = {1, 2, 3, 4};
        var response = new ResponseInputStream<>(GetObjectResponse.builder().contentLength((long) bytes.length).build(),
                new ByteArrayInputStream(bytes));
        when(client.getObject(any(GetObjectRequest.class))).thenReturn(response);

        var media = storage.read(UUID.randomUUID().toString(), UUID.randomUUID().toString(), UUID.randomUUID() + ".mp4");

        assertThat(media.size()).isEqualTo(bytes.length);
        assertThat(media.contentType()).isEqualTo("video/mp4");
        assertThat(media.resource().getInputStream().readAllBytes()).isEqualTo(bytes);
    }
}
