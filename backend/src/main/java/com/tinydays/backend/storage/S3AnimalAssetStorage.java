package com.tinydays.backend.storage;

import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.core.checksums.*;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.time.Duration;

@Component
public class S3AnimalAssetStorage implements AnimalAssetStorage {
    private final String endpoint, region, bucket, accessKey, secretKey;
    private S3Client client;

    public S3AnimalAssetStorage(@Value("${app.storage.endpoint:}") String endpoint,
                                @Value("${app.storage.region:ap-northeast-2}") String region,
                                @Value("${app.storage.bucket:}") String bucket,
                                @Value("${SUPABASE_S3_ACCESS_KEY_ID:}") String accessKey,
                                @Value("${SUPABASE_S3_SECRET_ACCESS_KEY:}") String secretKey) {
        this.endpoint = endpoint;
        this.region = region;
        this.bucket = bucket;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
    }

    private synchronized S3Client client() {
        if (client == null) {
            if (endpoint.isBlank() || bucket.isBlank() || accessKey.isBlank() || secretKey.isBlank())
                throw new StorageException();
            client = S3Client.builder().endpointOverride(URI.create(endpoint)).region(Region.of(region))
                    .forcePathStyle(true)
                    .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                    .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                    .httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(Duration.ofSeconds(5)).socketTimeout(Duration.ofSeconds(15)))
                    .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(30))).build();
        }
        return client;
    }

    private void validateKey(String key) {
        if (key == null || !key.matches("(?:animals|walks|world/(?:structure|map_tile|toy))/[a-f0-9-]{36}/[a-f0-9-]{36}\\.png"))
            throw new IllegalArgumentException("올바르지 않은 파일 경로입니다.");
    }

    @Override
    public void upload(String key, byte[] image) {
        validateKey(key);
        try {
            client().putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType("image/png")
                    .cacheControl("private, max-age=0").build(), RequestBody.fromBytes(image));
        } catch (RuntimeException exception) {
            throw new StorageException();
        }
    }

    @Override
    public byte[] read(String key) {
        validateKey(key);
        try (var stream = client().getObject(request -> request.bucket(bucket).key(key))) {
            byte[] bytes = stream.readNBytes(PngSpriteValidator.MAX_BYTES + 1);
            if (bytes.length > PngSpriteValidator.MAX_BYTES) throw new StorageException();
            return bytes;
        } catch (Exception exception) {
            throw new StorageException();
        }
    }

    @Override
    public void delete(String key) {
        validateKey(key);
        try {
            client().deleteObject(request -> request.bucket(bucket).key(key));
        } catch (RuntimeException exception) {
            throw new StorageException();
        }
    }

    @PreDestroy
    public synchronized void close() {
        if (client != null) client.close();
    }
}
