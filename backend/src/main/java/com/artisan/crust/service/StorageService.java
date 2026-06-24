package com.artisan.crust.service;

import com.artisan.crust.config.R2Properties;
import com.artisan.crust.dto.PresignRequest;
import com.artisan.crust.dto.PresignResponse;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
public class StorageService {

    private static final long EXPIRY_SECONDS = 300;
    private static final Map<String, String> ALLOWED = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private final S3Presigner presigner;
    private final R2Properties props;

    public StorageService(S3Presigner presigner, R2Properties props) {
        this.presigner = presigner;
        this.props = props;
    }

    public PresignResponse presignUpload(PresignRequest request) {
        String ext = ALLOWED.get(request.contentType());
        if (ext == null) {
            throw new IllegalArgumentException("Unsupported content type: " + request.contentType());
        }
        String objectKey = "products/" + UUID.randomUUID() + "." + ext;

        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(props.bucket())
                .key(objectKey)
                .contentType(request.contentType())
                .build();

        PresignedPutObjectRequest presigned = presigner.presignPutObject(
                PutObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofSeconds(EXPIRY_SECONDS))
                        .putObjectRequest(put)
                        .build());

        String publicUrl = props.publicBaseUrl() + "/" + objectKey;
        return new PresignResponse(objectKey, presigned.url().toString(), publicUrl, EXPIRY_SECONDS);
    }
}
