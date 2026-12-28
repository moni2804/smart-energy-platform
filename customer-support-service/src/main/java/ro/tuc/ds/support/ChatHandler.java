package ro.tuc.ds.support;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.PreDestroy;

/**
 * WebSocket transport (/ws) + chat application logic.
 *
 * Client message  -> forwarded to all administrators (with the client id)
 *                 -> automatic answer: rule-based first, AI (Gemini) when no rule matches
 * Admin message   -> delivered to the selected client id
 */
@Component
public class ChatHandler extends TextWebSocketHandler {

    record Identity(String userId, String role, String username) {
        boolean isAdmin() {
            return "ADMIN".equals(role);
        }
    }

    private static final int MAX_MESSAGE_LENGTH = 2000;

    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, Identity> identities = new ConcurrentHashMap<>();
    private final ExecutorService aiExecutor = Executors.newFixedThreadPool(4);
    private final RestClient http = RestClient.create();
    private final String authUrl;
    private final RuleEngine rules;
    private final AiAssistant ai;
    private ChatRelay relay;

    public ChatHandler(@Value("${AUTH_SERVICE_URL:http://auth-service:8083}") String authUrl,
                       RuleEngine rules, AiAssistant ai) {
        this.authUrl = authUrl;
        this.rules = rules;
        this.ai = ai;
        System.out.println("[SUPPORT] " + rules.size() + " chatbot rules loaded; AI support "
                + (ai.isEnabled() ? "ENABLED (Gemini)" : "DISABLED (set GEMINI_API_KEY)"));
    }

    void setRelay(ChatRelay relay) {
        this.relay = relay;
    }

    // ------------------------------------------------------------------ connection lifecycle

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = queryParam(session.getUri(), "token");
        if (token == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Missing token"));
            return;
        }
        try {
            // Same validation as Traefik ForwardAuth: signature, expiry and role are checked by Auth Service.
            ResponseEntity<Void> result = http.get().uri(authUrl + "/auth/validate")
                    .headers(h -> {
                        h.setBearerAuth(token);
                        h.add("X-Forwarded-Method", "GET");
                        h.add("X-Forwarded-Uri", "/api/devices/my");
                    })
                    .retrieve().toBodilessEntity();
            String id = result.getHeaders().getFirst("X-User-Id");
            String role = result.getHeaders().getFirst("X-User-Role");
            String name = result.getHeaders().getFirst("X-Username");
            if (id == null || role == null) {
                throw new IllegalStateException("Incomplete identity");
            }
            Identity identity = new Identity(id, role, name == null ? id : name);
            identities.put(session.getId(), identity);
            sessions.put(session.getId(), session);
            send(session, Map.of("type", "connected", "userId", id, "role", role, "username", identity.username(),
                    "aiEnabled", ai.isEnabled()));
        } catch (Exception e) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Invalid session"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
        identities.remove(session.getId());
    }

    // ------------------------------------------------------------------ incoming messages

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) throws Exception {
        Identity me = identities.get(session.getId());
        if (me == null) {
            return;
        }
        JsonNode node = json.readTree(textMessage.getPayload());
        String message = node.path("message").asText("").trim();
        if (message.isEmpty() || message.length() > MAX_MESSAGE_LENGTH) {
            send(session, Map.of("type", "error", "message", "Mesajul trebuie să aibă între 1 și 2000 de caractere."));
            return;
        }
        if (me.isAdmin()) {
            handleAdminMessage(session, me, node.path("to").asText("").trim(), message);
        } else {
            handleClientMessage(me, message);
        }
    }

    private void handleAdminMessage(WebSocketSession session, Identity admin, String target, String message) {
        if (target.isEmpty()) {
            send(session, Map.of("type", "error", "message", "Selectează clientul căruia îi răspunzi."));
            return;
        }
        relay.toUser(target, event("chat", admin, message));
        send(session, Map.of("type", "sent", "to", target, "message", message, "timestamp", Instant.now().toString()));
    }

    private void handleClientMessage(Identity client, String message) {
        // 1) Asynchronous delivery to the administrators, together with the user identifier.
        relay.toAdmins(event("chat", client, message));

        // 2) Automatic answer: rule-based, otherwise AI-driven.
        Optional<String> ruleAnswer = rules.answer(message);
        if (ruleAnswer.isPresent()) {
            reply(client, ruleAnswer.get(), "rule");
            return;
        }
        if (!ai.isEnabled()) {
            reply(client, "Nu am un răspuns automat pentru această întrebare. Mesajul a fost trimis administratorului.",
                    "forward");
            return;
        }
        aiExecutor.submit(() -> reply(client, ai.answer(message).orElse(
                "Asistentul AI nu este disponibil acum. Mesajul a fost trimis administratorului."), "ai"));
    }

    /** Sends the bot answer to the client and mirrors it to the admins, so they see the whole conversation. */
    private void reply(Identity client, String answer, String source) {
        Map<String, Object> toClient = new HashMap<>();
        toClient.put("type", "bot");
        toClient.put("source", source);
        toClient.put("message", answer);
        toClient.put("timestamp", Instant.now().toString());
        relay.toUser(client.userId(), toClient);

        Map<String, Object> toAdmins = new HashMap<>(toClient);
        toAdmins.put("to", client.userId());
        toAdmins.put("toName", client.username());
        relay.toAdmins(toAdmins);
    }

    private static Map<String, Object> event(String type, Identity from, String message) {
        Map<String, Object> event = new HashMap<>();
        event.put("type", type);
        event.put("from", from.userId());
        event.put("fromName", from.username());
        event.put("role", from.role());
        event.put("message", message);
        event.put("timestamp", Instant.now().toString());
        return event;
    }

    // ------------------------------------------------------------------ local delivery (called by relay/notifications)

    public void deliverToUser(String userId, Object payload) {
        identities.forEach((sessionId, identity) -> {
            if (identity.userId().equals(userId)) {
                send(sessions.get(sessionId), payload);
            }
        });
    }

    public void deliverToAdmins(Object payload) {
        identities.forEach((sessionId, identity) -> {
            if (identity.isAdmin()) {
                send(sessions.get(sessionId), payload);
            }
        });
    }

    private void send(WebSocketSession session, Object payload) {
        if (session == null) {
            return;
        }
        synchronized (session) {
            try {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json.writeValueAsString(payload)));
                }
            } catch (Exception ignored) {
                // the session is cleaned up in afterConnectionClosed
            }
        }
    }

    private static String queryParam(URI uri, String key) {
        if (uri == null || uri.getQuery() == null) {
            return null;
        }
        for (String pair : uri.getQuery().split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) {
                return kv[1];
            }
        }
        return null;
    }

    @PreDestroy
    void shutdown() {
        aiExecutor.shutdownNow();
    }
}
