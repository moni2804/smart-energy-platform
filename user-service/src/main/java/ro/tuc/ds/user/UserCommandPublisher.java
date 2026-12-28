package ro.tuc.ds.user;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import ro.tuc.ds.user.Dtos.UserRequest;

@Component
public class UserCommandPublisher {
    private final RabbitTemplate rabbit;
    private final CommandTracker tracker;
    public UserCommandPublisher(RabbitTemplate rabbit, CommandTracker tracker) { this.rabbit = rabbit; this.tracker = tracker; }
    public UUID publish(String type, UUID userId, UserRequest request) {
        UUID commandId = tracker.create();
        Map<String,Object> payload = new LinkedHashMap<>();
        payload.put("username", request.username()); payload.put("name", request.name());
        payload.put("email", request.email()); payload.put("address", request.address());
        payload.put("age", request.age()); payload.put("role", request.role()); payload.put("password", request.password());
        Map<String,Object> command = new LinkedHashMap<>();
        command.put("commandId", commandId.toString()); command.put("commandType", type);
        command.put("userId", userId == null ? null : userId.toString()); command.put("payload", payload);
        rabbit.convertAndSend(RabbitConfig.USER_COMMANDS_QUEUE, command);
        System.out.println("[USER SERVICE] Queued command " + type + " " + commandId);
        return commandId;
    }
}
