package ro.tuc.ds.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * AI-driven customer support: used only when no rule matches.
 * Calls the Google Gemini REST API (generateContent). The API key is read from the
 * GEMINI_API_KEY environment variable and never reaches the browser.
 */
@Component
public class AiAssistant {

    private static final String SYSTEM_PROMPT = """
            You are the customer-support assistant of an Energy Management System (EMS) web application.
            Users are clients who own smart-metering devices. Facts about the application:
            - Clients see their devices in "My devices" and hourly consumption (kWh) in "Historical energy consumption".
            - Measurements arrive every 10 minutes and are aggregated per hour.
            - An overconsumption alert is shown in real time when the hourly consumption exceeds the device maximum.
            - Only administrators create users, create devices and assign devices to users.
            Answer briefly (max 3 sentences), in the same language as the user (Romanian or English).
            If the question is unrelated to the EMS or needs an account change, say that the administrator
            has received the message and will answer in this chat. Never invent account data.
            """;

    private final String apiKey;
    private final String model;
    private final RestClient http;

    public AiAssistant(@Value("${GEMINI_API_KEY:}") String apiKey,
                       @Value("${GEMINI_MODEL:gemini-3.5-flash-lite}") String model) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(20_000);
        this.http = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .requestFactory(factory)
                .build();
    }

    public boolean isEnabled() {
        return !apiKey.isEmpty();
    }

    /** Blocking call: invoke it from a background thread, never from the WebSocket thread. */
    public Optional<String> answer(String userMessage) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", SYSTEM_PROMPT))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userMessage)))),
                "generationConfig", Map.of("maxOutputTokens", 300, "temperature", 0.3));
        try {
            JsonNode response = http.post()
                    .uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            String text = response == null ? "" :
                    response.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
            return text.isBlank() ? Optional.empty() : Optional.of(text.trim());
        } catch (Exception e) {
            System.out.println("[SUPPORT] AI request failed: " + e.getMessage());
            return Optional.empty();
        }
    }
}
