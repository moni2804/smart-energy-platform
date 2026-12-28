package ro.tuc.ds.support;

import java.util.HashMap;
import java.util.Map;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Delivers chat events to their recipients whichever replica they are connected to:
 * the event is published on a fanout exchange, every replica consumes it and pushes it
 * to the matching WebSocket sessions it holds.
 */
@Component
public class ChatRelay {

    public static final String TARGET_USER = "USER";
    public static final String TARGET_ADMINS = "ADMINS";

    private final RabbitTemplate rabbit;
    private final ChatHandler handler;

    public ChatRelay(RabbitTemplate rabbit, ChatHandler handler) {
        this.rabbit = rabbit;
        this.handler = handler;
        handler.setRelay(this);
    }

    public void toUser(String userId, Map<String, Object> payload) {
        publish(TARGET_USER, userId, payload);
    }

    public void toAdmins(Map<String, Object> payload) {
        publish(TARGET_ADMINS, null, payload);
    }

    private void publish(String target, String userId, Map<String, Object> payload) {
        Map<String, Object> envelope = new HashMap<>();
        envelope.put("target", target);
        envelope.put("userId", userId);
        envelope.put("payload", payload);
        rabbit.convertAndSend(SupportConfig.CHAT_RELAY_EXCHANGE, "", envelope);
    }

    @SuppressWarnings("unchecked")
    @RabbitListener(queues = "#{chatRelayQueue.name}")
    public void onRelayEvent(Map<String, Object> envelope) {
        Object payload = envelope.get("payload");
        if (!(payload instanceof Map)) {
            return;
        }
        if (TARGET_ADMINS.equals(envelope.get("target"))) {
            handler.deliverToAdmins(payload);
        } else {
            handler.deliverToUser(String.valueOf(envelope.get("userId")), payload);
        }
    }
}
