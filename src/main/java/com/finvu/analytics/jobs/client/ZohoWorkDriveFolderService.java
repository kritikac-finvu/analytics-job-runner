package com.finvu.analytics.jobs.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class ZohoWorkDriveFolderService {

    private static final Logger log = LoggerFactory.getLogger(ZohoWorkDriveFolderService.class);

    @Value("${zoho.workdrive.enabled:false}")
    private boolean enabled;

    @Value("${zoho.workdrive.upload-url:https://www.zohoapis.in/workdrive/api/v1/upload}")
    private String uploadUrl;

    private final ZohoOAuthTokenProvider tokens;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public ZohoWorkDriveFolderService(
            ZohoOAuthTokenProvider tokens,
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper) {
        this.tokens = tokens;
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
    }

    public String getOrCreateMonthFolder(YearMonth exportMonth, String parentFolderId) {
        if (!enabled) {
            throw new IllegalStateException("Zoho WorkDrive is not enabled");
        }

        String folderName = exportMonth.toString();
        String token = tokens.accessToken();
        String apiBase = uploadUrl.replace("/upload", "");

        String existing = findFolder(token, apiBase, parentFolderId, folderName);
        if (existing != null) {
            log.info("Found existing folder '{}' (id: {})", folderName, existing);
            return existing;
        }

        try {
            String created = createFolder(token, apiBase, parentFolderId, folderName);
            log.info("Created folder '{}' (id: {})", folderName, created);
            return created;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is4xxClientError()) {
                String retry = findFolder(tokens.accessToken(), apiBase, parentFolderId, folderName);
                if (retry != null) {
                    log.info("Found folder '{}' after race condition (id: {})", folderName, retry);
                    return retry;
                }
            }
            throw e;
        }
    }

    private String findFolder(String token, String apiBase, String parentId, String folderName) {
        String uri = UriComponentsBuilder.fromUriString(apiBase + "/files/" + parentId + "/files")
                .queryParam("page[limit]", 1000)
                .queryParam("page[next]", 0)
                .build()
                .toUriString();

        String json = restClient.get()
                .uri(uri)
                .header("Authorization", "Zoho-oauthtoken " + token)
                .header("Accept", "application/vnd.api+json")
                .retrieve()
                .body(String.class);

        if (json == null) {
            return null;
        }

        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode data = root.get("data");
            if (data == null || !data.isArray()) {
                return null;
            }

            for (JsonNode node : data) {
                JsonNode attrs = node.get("attributes");
                if (attrs != null
                        && attrs.path("is_folder").asBoolean(false)
                        && folderName.equals(attrs.path("name").asText())) {
                    return node.path("id").asText(null);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to parse folder list response: {}", e.getMessage());
        }
        return null;
    }

    private String createFolder(String token, String apiBase, String parentId, String name) {
        try {
            Map<String, Object> request = new LinkedHashMap<>();
            Map<String, Object> data = new LinkedHashMap<>();
            Map<String, Object> attrs = new LinkedHashMap<>();

            attrs.put("name", name);
            attrs.put("parent_id", parentId);
            data.put("type", "files");
            data.put("attributes", attrs);
            request.put("data", data);

            String payload = objectMapper.writeValueAsString(request);

            String json = restClient.post()
                    .uri(apiBase + "/files")
                    .header("Authorization", "Zoho-oauthtoken " + token)
                    .header("Accept", "application/vnd.api+json")
                    .contentType(MediaType.parseMediaType("application/vnd.api+json"))
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(json);
            return root.path("data").path("id").asText();
        } catch (RestClientResponseException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to create folder", e);
        }
    }
}
