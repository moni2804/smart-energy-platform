package ro.tuc.ds.device;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Configuration;
@Configuration
public class RabbitConfig {
 @Bean public Jackson2JsonMessageConverter jackson2JsonMessageConverter(){return new Jackson2JsonMessageConverter();}
 public static final String SYNC_EXCHANGE="ems.synchronization";
 public static final String DEVICE_COMMANDS_QUEUE="device.commands.queue";
 public static final String DEVICE_SYNC_QUEUE="device.synchronization.queue";
 public static final String MONITORING_SYNC_QUEUE="monitoring.synchronization.queue";
 public static final String MEASUREMENTS_QUEUE="device.measurements.queue";
 @Bean public Queue deviceCommandsQueue(){return QueueBuilder.durable(DEVICE_COMMANDS_QUEUE).build();}
 @Bean public TopicExchange synchronizationExchange(){return new TopicExchange(SYNC_EXCHANGE,true,false);}
 @Bean public Queue deviceSyncQueue(){return QueueBuilder.durable(DEVICE_SYNC_QUEUE).build();}
 @Bean public Queue monitoringSyncQueue(){return QueueBuilder.durable(MONITORING_SYNC_QUEUE).build();}
 @Bean public Queue measurementsQueue(){return QueueBuilder.durable(MEASUREMENTS_QUEUE).build();}
 @Bean public Binding deviceBinding(){return BindingBuilder.bind(deviceSyncQueue()).to(synchronizationExchange()).with("#");}
 @Bean public Binding monitoringBinding(){return BindingBuilder.bind(monitoringSyncQueue()).to(synchronizationExchange()).with("#");}
}
