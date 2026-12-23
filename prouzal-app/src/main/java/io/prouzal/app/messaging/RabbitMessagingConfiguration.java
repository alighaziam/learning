package io.prouzal.app.messaging;

import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMessagingConfiguration {
    @Bean
    TopicExchange prouzalEventsExchange(
            @Value("${prouzal.messaging.exchange:prouzal.events}") String name) {
        return new TopicExchange(name, true, false);
    }

    @Bean
    Queue notificationRequestedQueue() {
        return QueueBuilder.durable("prouzal.notification.requested")
                .deadLetterExchange("prouzal.events.dlx")
                .deadLetterRoutingKey("notification.requested.dead")
                .build();
    }

    @Bean
    Binding notificationRequestedBinding(Queue notificationRequestedQueue, TopicExchange prouzalEventsExchange) {
        return BindingBuilder.bind(notificationRequestedQueue).to(prouzalEventsExchange).with("notification.requested");
    }

    @Bean
    DirectExchange prouzalDeadLetterExchange() {
        return new DirectExchange("prouzal.events.dlx", true, false);
    }

    @Bean
    Queue notificationDeadLetterQueue() {
        return QueueBuilder.durable("prouzal.notification.requested.dead").build();
    }

    @Bean
    Binding notificationDeadLetterBinding(
            Queue notificationDeadLetterQueue, DirectExchange prouzalDeadLetterExchange) {
        return BindingBuilder.bind(notificationDeadLetterQueue)
                .to(prouzalDeadLetterExchange)
                .with("notification.requested.dead");
    }
    @Bean
    Queue analyticsEventsQueue() {
        return QueueBuilder.durable("prouzal.analytics.events").deadLetterExchange("prouzal.events.dlx").deadLetterRoutingKey("analytics.event.dead").build();
    }
    @Bean
    Binding analyticsEventsBinding(Queue analyticsEventsQueue, TopicExchange prouzalEventsExchange) {
        return BindingBuilder.bind(analyticsEventsQueue).to(prouzalEventsExchange).with("#");
    }
    @Bean
    Queue analyticsDeadLetterQueue() { return QueueBuilder.durable("prouzal.analytics.events.dead").build(); }
    @Bean
    Binding analyticsDeadLetterBinding(Queue analyticsDeadLetterQueue, DirectExchange prouzalDeadLetterExchange) {
        return BindingBuilder.bind(analyticsDeadLetterQueue).to(prouzalDeadLetterExchange).with("analytics.event.dead");
    }
}
