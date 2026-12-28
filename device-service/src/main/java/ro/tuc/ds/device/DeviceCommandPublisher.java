package ro.tuc.ds.device;
import java.util.LinkedHashMap; import java.util.Map; import java.util.UUID; import org.springframework.amqp.rabbit.core.RabbitTemplate; import org.springframework.stereotype.Component; import ro.tuc.ds.device.Dtos.DeviceRequest;
@Component public class DeviceCommandPublisher {
 private final RabbitTemplate rabbit; private final CommandTracker tracker;
 public DeviceCommandPublisher(RabbitTemplate rabbit,CommandTracker tracker){this.rabbit=rabbit;this.tracker=tracker;}
 public UUID publish(String type,UUID deviceId,UUID userId,DeviceRequest request){
  UUID commandId=tracker.create(); Map<String,Object> p=new LinkedHashMap<>();
  if(request!=null){p.put("name",request.name());p.put("description",request.description());p.put("manufacturer",request.manufacturer());p.put("maxConsumption",request.maxConsumption());p.put("userId",request.userId()==null?null:request.userId().toString());}
  Map<String,Object> c=new LinkedHashMap<>();c.put("commandId",commandId.toString());c.put("commandType",type);c.put("deviceId",deviceId==null?null:deviceId.toString());c.put("userId",userId==null?null:userId.toString());c.put("payload",p);
  rabbit.convertAndSend(RabbitConfig.DEVICE_COMMANDS_QUEUE,c);System.out.println("[DEVICE SERVICE] Queued command "+type+" "+commandId);return commandId;
 }
}
