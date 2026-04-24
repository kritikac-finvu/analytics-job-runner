package com.finvu.analytics.jobs.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class ZohoOAuthTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(ZohoOAuthTokenProvider.class);

    @Value("${zoho.workdrive.enabled:false}")
    private boolean enabled;

    @Value("${zoho.workdrive.token-url:https://accounts.zoho.in/oauth/v2/token}")
    private String tokenUrl;

    @Value("${zoho.workdrive.client-id:}")
    private String clientId;

    @Value("${zoho.workdrive.client-secret:}")
    private String clientSecret;

    @Value("${zoho.workdrive.refresh-token:}")
    private String refreshToken;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    private volatile String cachedAccessToken;
    private volatile Instant tokenExpiry = Instant.EPOCH;

    public ZohoOAuthTokenProvider(RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
    }

    public String accessToken() {
        Instant now = Instant.now();
        if (cachedAccessToken != null && now.isBefore(tokenExpiry)) {
            return cachedAccessToken;
        }
        synchronized (this) {
            now = Instant.now();
            if (cachedAccessToken != null && now.isBefore(tokenExpiry)) {
                return cachedAccessToken;
            }
            refreshToken();
            return cachedAccessToken;
        }
    }

    private void refreshToken() {
        if (!enabled) {
            throw new IllegalStateException("Zoho WorkDrive is not enabled");
        }
        if (clientId.isBlank() || clientSecret.isBlank() || refreshToken.isBlank()) {
            throw new IllegalStateException("Zoho OAuth credentials not configured");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("refresh_token", refreshToken);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        String response = restClient.post()
                .uri(tokenUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);

        if (response == null || response.isBlank()) {
            throw new IllegalStateException("Zoho token response empty");
        }

        try {
            JsonNode root = objectMapper.readTree(response);
            if (root.has("error")) {
                throw new IllegalStateException("Zoho OAuth error: " + root.get("error").asText());
            }

            String token = root.path("access_token").asText(null);
            if (token == null || token.isBlank()) {
                throw new IllegalStateException("Missing access_token in response");
            }

            long expiresIn = root.path("expires_in").asLong(3600);
            long skew = Math.min(120, expiresIn / 10);

            cachedAccessToken = token;
            tokenExpiry = Instant.now().plusSeconds(expiresIn - skew);

            log.info("Zoho OAuth token refreshed successfully (expires in {} seconds)", expiresIn);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse Zoho token response", e);
        }
    }
}
