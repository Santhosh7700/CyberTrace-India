package com.cybertrace.india;

import com.cybertrace.india.exception.ResourceNotFoundException;
import com.cybertrace.india.service.S3StorageService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.Resource;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3StorageServiceTest {

    @Test
    void storeUploadsWithSafeObjectKeyContentTypeAndLength() {
        S3Client mockS3 = mock(S3Client.class);
        S3StorageService service = createService(mockS3);

        byte[] data = "evidence-payload".getBytes(StandardCharsets.UTF_8);
        String key = service.store(
                "CTI/2027 001",
                "receipt.PNG",
                new ByteArrayInputStream(data),
                "image/png",
                data.length);

        assertThat(key).matches("CTI_2027_001/[0-9a-f-]+\\.png");

        ArgumentCaptor<PutObjectRequest> reqCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(mockS3).putObject(reqCaptor.capture(), any(RequestBody.class));
        assertThat(reqCaptor.getValue().bucket()).isEqualTo("cybertrace-evidence");
        assertThat(reqCaptor.getValue().key()).isEqualTo(key);
        assertThat(reqCaptor.getValue().contentType()).isEqualTo("image/png");
        assertThat(reqCaptor.getValue().contentLength()).isEqualTo((long) data.length);
    }

    @Test
    void loadAsResourceReturnsStreamAndMapsMissingKeyToNotFound() throws Exception {
        S3Client mockS3 = mock(S3Client.class);
        S3StorageService service = createService(mockS3);

        byte[] data = "hello-r2".getBytes(StandardCharsets.UTF_8);
        ResponseInputStream<GetObjectResponse> stream = new ResponseInputStream<>(
                GetObjectResponse.builder().build(),
                AbortableInputStream.create(new ByteArrayInputStream(data)));
        when(mockS3.getObject(any(GetObjectRequest.class))).thenReturn(stream);

        Resource res = service.loadAsResource("CTI-2027-01/file.txt");
        assertThat(res.getInputStream().readAllBytes()).isEqualTo(data);

        when(mockS3.getObject(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("missing").build());

        assertThatThrownBy(() -> service.loadAsResource("CTI-2027-01/missing.txt"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void loadAsResourceRejectsPathTraversalAndDeleteIsBestEffort() {
        S3Client mockS3 = mock(S3Client.class);
        S3StorageService service = createService(mockS3);

        assertThatThrownBy(() -> service.loadAsResource("../secret.txt"))
                .isInstanceOf(ResourceNotFoundException.class);

        doThrow(new RuntimeException("s3 error")).when(mockS3).deleteObject(any(DeleteObjectRequest.class));
        service.delete("CTI-2027-01/file.txt");
        verify(mockS3).deleteObject(any(DeleteObjectRequest.class));
    }

    private S3StorageService createService(S3Client mockS3) {
        try {
            var ctor = S3StorageService.class.getDeclaredConstructor(S3Client.class, String.class);
            ctor.setAccessible(true);
            return ctor.newInstance(mockS3, "cybertrace-evidence");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
