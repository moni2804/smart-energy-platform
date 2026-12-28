package ro.tuc.ds.support;

import java.util.HashMap;
import java.util.Map;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * WebSocket notifications: consumes overconsumption events from the Monitoring replicas
 * and pushes them only to the device owner and to the connected administrators.
 */
@Component
public class NotificationConsumer {

    private final ChatHandler handler;

    public NotificationConsumer(ChatHandler handler) {
        this.handler = handler;
    }

    @RabbitListener(queues = "#{notificationQueue.name}")
    public void onNotification(Map<String, Object> event) {
        Map<String, Object> payload = new HashMap<>(event);
        payload.put("type", "notification");
        Object owner = event.get("userId");
        if (owner != null) {
            handler.deliverToUser(String.valueOf(owner), payload);
        }
        handler.deliverToAdmins(payload);
        System.out.println("[SUPPORT] overconsumption notification delivered: " + payload);
    }
}
