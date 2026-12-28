package ro.tuc.ds.device;
import java.util.Map; import java.util.UUID; import java.util.concurrent.ConcurrentHashMap; import org.springframework.stereotype.Component;
@Component public class CommandTracker {
 private final Map<UUID,Map<String,Object>> commands=new ConcurrentHashMap<>();
 public UUID create(){UUID id=UUID.randomUUID();commands.put(id,new ConcurrentHashMap<>(Map.of("status","PENDING")));return id;}
 public void success(UUID id,Object result){Map<String,Object>s=commands.get(id);if(s!=null){s.put("status","SUCCEEDED");s.put("result",result);}}
 public void failure(UUID id,Exception e){Map<String,Object>s=commands.get(id);if(s!=null){s.put("status","FAILED");s.put("message",e.getMessage()==null?"Command failed":e.getMessage());}}
 public Map<String,Object> get(UUID id){return commands.get(id);}
}
