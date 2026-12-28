package ro.tuc.ds.device;
import java.util.Map; import java.util.UUID; import org.springframework.amqp.rabbit.annotation.RabbitListener; import org.springframework.stereotype.Component; import ro.tuc.ds.device.Dtos.DeviceRequest;
@Component public class DeviceCommandConsumer {
 private final DeviceService service; private final CommandTracker tracker;
 public DeviceCommandConsumer(DeviceService service,CommandTracker tracker){this.service=service;this.tracker=tracker;}
 @SuppressWarnings("unchecked")
 @RabbitListener(queues=RabbitConfig.DEVICE_COMMANDS_QUEUE) public void consume(Map<String,Object> c){
  UUID commandId=UUID.fromString(String.valueOf(c.get("commandId")));
  try{String type=String.valueOf(c.get("commandType"));UUID deviceId=c.get("deviceId")==null?null:UUID.fromString(String.valueOf(c.get("deviceId")));UUID userId=c.get("userId")==null?null:UUID.fromString(String.valueOf(c.get("userId")));
   Map<String,Object> p=(Map<String,Object>)c.get("payload");DeviceRequest r=p==null?null:new DeviceRequest((String)p.get("name"),(String)p.get("description"),(String)p.get("manufacturer"),p.get("maxConsumption")==null?null:((Number)p.get("maxConsumption")).doubleValue(),p.get("userId")==null?null:UUID.fromString(String.valueOf(p.get("userId"))));Object result;
   switch(type){
       case "CREATE_DEVICE"->result=service.create(r);
       case "UPDATE_DEVICE"->result=service.update(deviceId,r);
       case "DELETE_DEVICE"->{service.delete(deviceId);
           result=Map.of("deleted",true);}
       case "ASSIGN_DEVICE"->result=service.assign(deviceId,userId);
       case "UNASSIGN_DEVICE"->result=service.unassign(deviceId);
       default->throw new IllegalArgumentException("Unknown command: "+type);}
   tracker.success(commandId,result);System.out.println("[DEVICE SERVICE] Command completed "+commandId);
  }catch(Exception e){tracker.failure(commandId,e);System.err.println("[DEVICE SERVICE] Command failed "+commandId+": "+e.getMessage());}
 }
}
