package ro.tuc.ds.user;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class CommandTracker {
    private final Map<UUID, Map<String, Object>> commands = new ConcurrentHashMap<>();
    public UUID create() {
        UUID id = UUID.randomUUID();
        commands.put(id, new ConcurrentHashMap<>(Map.of("status", "PENDING")));
        return id;
    }
    public void success(UUID id, Object result) {
        Map<String, Object> state = commands.get(id);
        if (state != null) { state.put("status", "SUCCEEDED"); state.put("result", result); }
    }
    public void failure(UUID id, Exception error) {
        Map<String, Object> state = commands.get(id);
        if (state != null) { state.put("status", "FAILED"); state.put("message", error.getMessage() == null ? "Command failed" : error.getMessage()); }
    }
    public Map<String, Object> get(UUID id) { return commands.get(id); }
}
