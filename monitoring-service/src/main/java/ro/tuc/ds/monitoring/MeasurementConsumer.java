package ro.tuc.ds.monitoring;

import java.time.OffsetDateTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;

@Component
public class MeasurementConsumer {
    private final HourlyConsumptionRepository repository;
    private final DeviceOwnerRepository owners;
    private final RabbitTemplate rabbit;
    @Value("${app.replica-id:1}") private String replicaId;

    public MeasurementConsumer(HourlyConsumptionRepository repository, DeviceOwnerRepository owners, RabbitTemplate rabbit) {
        this.repository = repository; this.owners = owners; this.rabbit = rabbit;
    }

    @RabbitListener(queues = "${app.rabbit.ingest-queue:monitoring.ingest.1}")
    @Transactional
    public void consume(Map<String, Object> message) {
        System.out.println("[MONITORING " + replicaId + "] Measurement received: " + message);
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
        double before = row.getEnergyKwh();
        row.add(value);
        repository.save(row);

        // Overconsumption = the computed HOURLY total exceeds the device maximum.
        // The alert is emitted only once per device/hour, when the threshold is crossed.
        Object maxRaw = message.get("max_consumption");
        if (maxRaw != null && !String.valueOf(maxRaw).isBlank()) {
            double max = Double.parseDouble(String.valueOf(maxRaw));
            if (before <= max && row.getEnergyKwh() > max) {
                Map<String, Object> alert = new HashMap<>();
                alert.put("event", "OVERCONSUMPTION");
                alert.put("deviceId", deviceId.toString());
                alert.put("userId", userId == null ? null : userId.toString());
                alert.put("hourStart", hour.toString());
                alert.put("measured", Math.round(row.getEnergyKwh() * 1000.0) / 1000.0);
                alert.put("maximum", max);
                alert.put("timestamp", String.valueOf(message.get("timestamp")));
                alert.put("replica", replicaId);
                rabbit.convertAndSend(RabbitConfig.NOTIFICATION_EXCHANGE, "overconsumption", alert);
                System.out.println("[MONITORING " + replicaId + "] Overconsumption notification published: " + alert);
            }
        }
    }

    @RabbitListener(queues = "${app.rabbit.sync-queue:monitoring.synchronization.queue}")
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
