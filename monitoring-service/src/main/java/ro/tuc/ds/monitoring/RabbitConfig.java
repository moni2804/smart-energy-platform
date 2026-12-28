package ro.tuc.ds.monitoring;
import org.springframework.amqp.core.*; import org.springframework.context.annotation.Bean;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter; import org.springframework.context.annotation.Configuration;
@Configuration public class RabbitConfig {
 @Bean public Jackson2JsonMessageConverter jackson2JsonMessageConverter(){return new Jackson2JsonMessageConverter();}
 public static final String SYNC_EXCHANGE="ems.synchronization", SYNC_QUEUE="monitoring.synchronization.queue", MEASUREMENTS_QUEUE="device.measurements.queue";
 @Bean TopicExchange synchronizationExchange(){return new TopicExchange(SYNC_EXCHANGE,true,false);}
 @Bean Queue syncQueue(){return QueueBuilder.durable(SYNC_QUEUE).build();}
 @Bean Queue measurementsQueue(){return QueueBuilder.durable(MEASUREMENTS_QUEUE).build();}
 @Bean Binding syncBinding(){return BindingBuilder.bind(syncQueue()).to(synchronizationExchange()).with("#");}
}
