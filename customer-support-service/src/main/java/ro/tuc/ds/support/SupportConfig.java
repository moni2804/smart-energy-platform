package ro.tuc.ds.support;

import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket endpoint + RabbitMQ topology.
 *
 * Both exchanges are FANOUT and every replica of this service binds its own exclusive,
 * auto-delete queue to them. A WebSocket session lives in exactly one replica, so each
 * replica receives every event and delivers it only to the sessions it holds locally.
 * This makes the service safe to run with several replicas in Docker Swarm.
 */
@Configuration
@EnableWebSocket
@EnableRabbit
public class SupportConfig implements WebSocketConfigurer {

    /** Overconsumption notifications published by the Monitoring replicas. */
    public static final String NOTIFICATION_EXCHANGE = "ems.notifications";
    /** Chat events exchanged between replicas of the Customer Support / WebSocket service. */
    public static final String CHAT_RELAY_EXCHANGE = "ems.chat.relay";

    private final ChatHandler handler;
    private final String[] allowedOrigins;

    public SupportConfig(ChatHandler handler,
                         @Value("${WEBSOCKET_ALLOWED_ORIGINS:http://localhost,http://127.0.0.1}") String origins) {
        this.handler = handler;
        this.allowedOrigins = origins.split(",");
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws").setAllowedOriginPatterns(allowedOrigins);
    }

    @Bean
    Jackson2JsonMessageConverter jsonConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    FanoutExchange notificationExchange() {
        return new FanoutExchange(NOTIFICATION_EXCHANGE, true, false);
    }

    @Bean
    AnonymousQueue notificationQueue() {
        return new AnonymousQueue();
    }

    @Bean
    Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange());
    }

    @Bean
    FanoutExchange chatRelayExchange() {
        return new FanoutExchange(CHAT_RELAY_EXCHANGE, true, false);
    }

    @Bean
    AnonymousQueue chatRelayQueue() {
        return new AnonymousQueue();
    }

    @Bean
    Binding chatRelayBinding() {
        return BindingBuilder.bind(chatRelayQueue()).to(chatRelayExchange());
    }
}
