package ro.tuc.ds.monitoring;
import org.springframework.amqp.core.*; import org.springframework.context.annotation.Bean; import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter; import org.springframework.context.annotation.Configuration;
@Configuration public class RabbitConfig {
 @Bean public Jackson2JsonMessageConverter jackson2JsonMessageConverter(){return new Jackson2JsonMessageConverter();}
 public static final String SYNC_EXCHANGE="ems.synchronization";
 /** Fanout exchange for real-time notifications; every WebSocket replica binds its own queue. */
 public static final String NOTIFICATION_EXCHANGE="ems.notifications";
 @Bean FanoutExchange notificationExchange(){return new FanoutExchange(NOTIFICATION_EXCHANGE,true,false);}
 @Value("${app.rabbit.ingest-queue:monitoring.ingest.1}") private String ingestQueueName;
 @Value("${app.rabbit.sync-queue:monitoring.synchronization.queue}") private String syncQueueName;
 @Bean TopicExchange synchronizationExchange(){return new TopicExchange(SYNC_EXCHANGE,true,false);}
 @Bean Queue syncQueue(){return QueueBuilder.durable(syncQueueName).build();}
 @Bean Queue measurementsQueue(){return QueueBuilder.durable(ingestQueueName).build();}
 @Bean Binding syncBinding(){return BindingBuilder.bind(syncQueue()).to(synchronizationExchange()).with("#");}
}
