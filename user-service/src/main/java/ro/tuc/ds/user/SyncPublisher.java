package ro.tuc.ds.user;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class SyncPublisher {
    private final RabbitTemplate rabbit;

    public SyncPublisher(RabbitTemplate rabbit) { this.rabbit = rabbit; }

    public void userCreated(User user) { publish(user, "USER_CREATED"); }
    public void userUpdated(User user) { publish(user, "USER_UPDATED"); }
    public void userDeleted(User user) { publish(user, "USER_DELETED"); }

    private void publish(User user, String eventType) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", java.util.UUID.randomUUID().toString());
        event.put("eventType", eventType);
        event.put("userId", user.getId().toString());
        event.put("username", user.getUsername());
        event.put("name", user.getName());
        event.put("email", user.getEmail());
        event.put("role", user.getRole());
        event.put("occurredAt", java.time.Instant.now().toString());
        rabbit.convertAndSend(RabbitConfig.SYNC_EXCHANGE, "user." + eventType.toLowerCase(), event);
        System.out.println("[USER SERVICE] Published " + eventType + ": " + event);
    }
}
