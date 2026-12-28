package ro.tuc.ds.monitoring;

import java.time.OffsetDateTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class MeasurementConsumer {
    private final HourlyConsumptionRepository repository;
    private final DeviceOwnerRepository owners;

    public MeasurementConsumer(HourlyConsumptionRepository repository, DeviceOwnerRepository owners) {
        this.repository = repository; this.owners = owners;
    }

    @RabbitListener(queues = RabbitConfig.MEASUREMENTS_QUEUE)
    @Transactional
    public void consume(Map<String, Object> message) {
        System.out.println("[MONITORING] Measurement received: " + message);
        UUID deviceId = UUID.fromString(String.valueOf(message.get("device_id")));
        UUID userId = message.get("user_id") == null || String.valueOf(message.get("user_id")).isBlank()
                ? owners.findById(deviceId).map(DeviceOwner::getUserId).orElse(null)
                : UUID.fromString(String.valueOf(message.get("user_id")));
        var timestamp = OffsetDateTime.parse(String.valueOf(message.get("timestamp"))).toInstant();
        double value = Double.parseDouble(String.valueOf(message.get("measurement_value")));
        LocalDateTime hour = LocalDateTime.ofInstant(timestamp, ZoneId.of("Europe/Bucharest"))
                .withMinute(0).withSecond(0).withNano(0);
        HourlyConsumption row = repository.findByDeviceIdAndHourStart(deviceId, hour)
                .orElseGet(() -> new HourlyConsumption(deviceId, userId, hour, 0));
        row.add(value);
        repository.save(row);
    }

    @RabbitListener(queues = RabbitConfig.SYNC_QUEUE)
    @Transactional
    public void sync(Map<String, Object> event) {
        String type = String.valueOf(event.get("eventType"));
        System.out.println("[MONITORING] Synchronization event received: " + event);

        if ("DEVICE_CREATED".equals(type) || "DEVICE_UPDATED".equals(type)) {
            UUID deviceId = UUID.fromString(String.valueOf(event.get("deviceId")));
            Object rawUserId = event.get("userId");
            UUID userId = rawUserId == null || String.valueOf(rawUserId).isBlank()
                    ? null : UUID.fromString(String.valueOf(rawUserId));
            DeviceOwner owner = owners.findById(deviceId)
                    .orElseGet(() -> new DeviceOwner(deviceId, userId));
            owner.setUserId(userId);
            owners.save(owner);
        } else if ("DEVICE_DELETED".equals(type)) {
            UUID deviceId = UUID.fromString(String.valueOf(event.get("deviceId")));
            owners.deleteById(deviceId);
        } else if ("USER_DELETED".equals(type)) {
            UUID userId = UUID.fromString(String.valueOf(event.get("userId")));
            var affectedOwners = owners.findAllByUserId(userId);
            affectedOwners.forEach(owner -> owner.setUserId(null));
            owners.saveAll(affectedOwners);
        }
    }
}
