package ro.tuc.ds.device;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class SyncPublisher {
    private final RabbitTemplate rabbit;

    public SyncPublisher(RabbitTemplate rabbit) { this.rabbit = rabbit; }

    public void deviceCreated(Device device) { publish(device, "DEVICE_CREATED"); }
    public void deviceUpdated(Device device) { publish(device, "DEVICE_UPDATED"); }
    public void deviceDeleted(Device device) { publish(device, "DEVICE_DELETED"); }

    private void publish(Device device, String eventType) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", java.util.UUID.randomUUID().toString());
        event.put("eventType", eventType);
        event.put("deviceId", device.getId().toString());
        event.put("name", device.getName());
        event.put("description", device.getDescription());
        event.put("manufacturer", device.getManufacturer());
        event.put("maxConsumption", device.getMaxConsumption());
        event.put("userId", device.getUserId() == null ? null : device.getUserId().toString());
        event.put("occurredAt", java.time.Instant.now().toString());
        rabbit.convertAndSend(RabbitConfig.SYNC_EXCHANGE, "device." + eventType.toLowerCase(), event);
        System.out.println("[DEVICE SERVICE] Published " + eventType + ": " + event);
    }
}
