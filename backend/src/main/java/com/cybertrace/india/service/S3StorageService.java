package com.cybertrace.india.service;

import com.cybertrace.india.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.InputStream;
import java.net.URI;
import java.util.UUID;

/**
 * S3-compatible private evidence storage implementation (e.g., Supabase Storage).
 * Activated only when app.storage.provider=s3.
 */
@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3")
public class S3StorageService implements StorageService {

    private final S3Client s3Client;
    private final String bucket;

    @Autowired
    public S3StorageService(
            @Value("${app.storage.s3.endpoint}") String endpoint,
            @Value("${app.storage.s3.region:us-east-1}") String region,
            @Value("${app.storage.s3.bucket}") String bucket,
            @Value("${app.storage.s3.access-key-id}") String accessKeyId,
            @Value("${app.storage.s3.secret-access-key}") String secretAccessKey) {
        if (endpoint == null || endpoint.isBlank()) {
            throw new IllegalStateException("S3 endpoint must be configured when app.storage.provider=s3");
        }
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("S3 bucket must be configured when app.storage.provider=s3");
        }
        if (accessKeyId == null || accessKeyId.isBlank() || secretAccessKey == null || secretAccessKey.isBlank()) {
            throw new IllegalStateException("S3 credentials must be configured when app.storage.provider=s3");
        }

        this.bucket = bucket;
        this.s3Client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build();
    }

    S3StorageService(S3Client s3Client, String bucket) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    @Override
    public String store(String reportReference, String originalFilename, InputStream content, String contentType, long size) {
        if (reportReference == null || reportReference.isBlank()) {
            throw new SecurityException("Invalid report reference");
        }
        String safeRef = sanitizeSegment(reportReference);
        String extension = extractSafeExtension(originalFilename);
        String objectKey = safeRef + "/" + UUID.randomUUID() + extension;

        PutObjectRequest.Builder req = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentLength(size);
        if (contentType != null && !contentType.isBlank()) {
            req.contentType(contentType);
        }

        try {
            s3Client.putObject(req.build(), RequestBody.fromInputStream(content, size));
            return objectKey;
        } catch (S3Exception ex) {
            throw new IllegalStateException("Failed to store evidence file in object storage", ex);
        }
    }

    @Override
    public Resource loadAsResource(String storagePath) {
        String safeKey = validateStorageKey(storagePath);
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(safeKey)
                    .build();
            ResponseInputStream<GetObjectResponse> response = s3Client.getObject(request);
            return new InputStreamResource(response);
        } catch (NoSuchKeyException ex) {
            throw new ResourceNotFoundException("Evidence file not found");
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new ResourceNotFoundException("Evidence file not found");
            }
            throw new IllegalStateException("Failed to retrieve evidence file from object storage", ex);
        }
    }

    @Override
    public void delete(String storagePath) {
        try {
            String safeKey = validateStorageKey(storagePath);
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(safeKey)
                    .build());
        } catch (RuntimeException ignored) {
            // Best-effort cleanup
        }
    }

    private String validateStorageKey(String storagePath) {
        if (storagePath == null || storagePath.isBlank() || storagePath.contains("..") || storagePath.contains("\\")) {
            throw new ResourceNotFoundException("Evidence file not found");
        }
        return storagePath;
    }

    private String sanitizeSegment(String value) {
        return value.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private String extractSafeExtension(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        int lastDot = originalFilename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == originalFilename.length() - 1) {
            return "";
        }
        String ext = originalFilename.substring(lastDot).toLowerCase();
        return ext.matches("\\.[a-z0-9]{1,10}") ? ext : "";
    }
}
