package com.finvu.analytics.jobs.client;

import java.net.URI;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class ZohoWorkDriveUploadClient {

    private static final Logger log = LoggerFactory.getLogger(ZohoWorkDriveUploadClient.class);

    @Value("${zoho.workdrive.enabled:false}")
    private boolean enabled;

    @Value("${zoho.workdrive.upload-url:https://www.zohoapis.in/workdrive/api/v1/upload}")
    private String uploadUrl;

    private final ZohoOAuthTokenProvider tokens;
    private final RestClient restClient;

    public ZohoWorkDriveUploadClient(ZohoOAuthTokenProvider tokens, RestClient.Builder restClientBuilder) {
        this.tokens = tokens;
        this.restClient = restClientBuilder.build();
    }

    public void upload(Path filePath, String remoteFilename, String parentFolderId) {
        if (!enabled) {
            log.info("Zoho WorkDrive upload skipped (disabled)");
            return;
        }
        if (parentFolderId == null || parentFolderId.isBlank()) {
            throw new IllegalStateException("Parent folder ID is required");
        }

        String token = tokens.accessToken();
        long backoff = 500;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                doUpload(token, filePath, remoteFilename, parentFolderId);
                log.info("Uploaded '{}' to Zoho WorkDrive", remoteFilename);
                return;
            } catch (RestClientResponseException e) {
                boolean canRetry = e.getStatusCode().is5xxServerError() || e.getStatusCode().value() == 429;
                if (!canRetry || attempt == 3) {
                    throw e;
                }
                log.warn("Upload attempt {} failed (HTTP {}), retrying...", attempt, e.getStatusCode().value());
            } catch (RuntimeException e) {
                if (attempt == 3) {
                    throw e;
                }
                log.warn("Upload attempt {} failed ({}), retrying...", attempt, e.getClass().getSimpleName());
            }

            try {
                Thread.sleep(backoff);
                backoff = Math.min(backoff * 2, 30_000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Upload interrupted", ie);
            }
        }
    }

    private void doUpload(String accessToken, Path filePath, String remoteFilename, String parentFolderId) {
        FileSystemResource resource = new FileSystemResource(filePath.toFile()) {
            @Override
            public String getFilename() {
                return remoteFilename;
            }
        };

        URI uri = UriComponentsBuilder.fromUriString(uploadUrl)
                .queryParam("parent_id", parentFolderId)
                .queryParam("filename", remoteFilename)
                .queryParam("override-name-exist", "true")
                .build()
                .toUri();

        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("content", resource, MediaType.APPLICATION_OCTET_STREAM);

        restClient.post()
                .uri(uri)
                .header("Authorization", "Zoho-oauthtoken " + accessToken)
                .body(body.build())
                .retrieve()
                .toBodilessEntity();
    }
}
