package com.artisan.crust.service;

import com.artisan.crust.config.R2Properties;
import com.artisan.crust.dto.PresignRequest;
import com.artisan.crust.dto.PresignResponse;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StorageServiceTest {

    private final R2Properties props = new R2Properties(
            "https://acct.r2.cloudflarestorage.com", "auto",
            "akey", "skey", "test-bucket", "https://cdn.example.com");

    private final S3Presigner presigner = S3Presigner.builder()
            .region(Region.of(props.region()))
            .endpointOverride(URI.create(props.endpoint()))
            .credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(props.accessKey(), props.secretKey())))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build();

    private final StorageService service = new StorageService(presigner, props);

    @Test
    void presignProducesUploadUrlPublicUrlAndKey() {
        PresignResponse res = service.presignUpload(new PresignRequest("image/png", "cake.png"));

        assertThat(res.objectKey()).startsWith("products/").endsWith(".png");
        assertThat(res.publicUrl()).isEqualTo("https://cdn.example.com/" + res.objectKey());
        assertThat(res.uploadUrl())
                .contains("test-bucket")
                .contains(res.objectKey())
                .contains("X-Amz-Signature")
                .contains("X-Amz-Expires");
        assertThat(res.expiresInSeconds()).isEqualTo(300);
    }

    @Test
    void presignRejectsDisallowedContentType() {
        assertThatThrownBy(() -> service.presignUpload(new PresignRequest("application/pdf", "x.pdf")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
