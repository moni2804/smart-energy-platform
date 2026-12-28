package ro.tuc.ds.device;

import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SyncListener {
    private final SyncedUserRepository users;
    private final DeviceService devices;

    public SyncListener(SyncedUserRepository users, DeviceService devices) {
        this.users = users; this.devices = devices;
    }

    @RabbitListener(queues = RabbitConfig.DEVICE_SYNC_QUEUE)
    @Transactional
    public void receive(Map<String, Object> event) {
        String type = String.valueOf(event.get("eventType"));
        if ("USER_CREATED".equals(type) || "USER_UPDATED".equals(type)) {
            UUID id = UUID.fromString(String.valueOf(event.get("userId")));
            SyncedUser user = users.findById(id).orElseGet(() -> new SyncedUser(id,
                    String.valueOf(event.get("username")), String.valueOf(event.get("role"))));
            user.setUsername(String.valueOf(event.get("username")));
            user.setRole(String.valueOf(event.get("role")));
            users.save(user);
        } else if ("USER_DELETED".equals(type)) {
            UUID id = UUID.fromString(String.valueOf(event.get("userId")));
            devices.unassignAllFromUser(id);
            users.deleteById(id);
        }
        System.out.println("[DEVICE SERVICE] Synchronization event consumed: " + event);
    }
}
