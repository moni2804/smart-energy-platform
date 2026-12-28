package ro.tuc.ds.user;

import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import ro.tuc.ds.user.Dtos.UserRequest;

@Component
public class UserCommandConsumer {
    private final UserService service;
    private final CommandTracker tracker;
    public UserCommandConsumer(UserService service, CommandTracker tracker) { this.service = service; this.tracker = tracker; }

    @SuppressWarnings("unchecked")
    @RabbitListener(queues = RabbitConfig.USER_COMMANDS_QUEUE)
    public void consume(Map<String,Object> command) {
        UUID commandId = UUID.fromString(String.valueOf(command.get("commandId")));
        try {
            String type = String.valueOf(command.get("commandType"));
            UUID userId = command.get("userId") == null ? null : UUID.fromString(String.valueOf(command.get("userId")));
            Map<String,Object> p = (Map<String,Object>) command.get("payload");
            UserRequest request = p == null ? null : new UserRequest(
                (String)p.get("username"), (String)p.get("name"), (String)p.get("email"),
                (String)p.get("address"), p.get("age") == null ? null : ((Number)p.get("age")).intValue(),
                (String)p.get("role"), (String)p.get("password"));
            Object result;
            switch (type) {
                case "CREATE_USER" -> result = service.create(request);
                case "UPDATE_USER" -> result = service.update(userId, request);
                case "DELETE_USER" -> { service.delete(userId); result = Map.of("deleted", true); }
                default -> throw new IllegalArgumentException("Unknown command: " + type);
            }
            tracker.success(commandId, result);
            System.out.println("[USER SERVICE] Command completed " + commandId);
        } catch (Exception e) {
            tracker.failure(commandId, e);
            System.err.println("[USER SERVICE] Command failed " + commandId + ": " + e.getMessage());
        }
    }
}
