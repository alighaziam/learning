package io.prouzal.app.messaging;
import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
public class RabbitMessagingConfiguration{
 @Bean TopicExchange prouzalEventsExchange(@Value("${prouzal.messaging.exchange:prouzal.events}") String name){return new TopicExchange(name,true,false);}
}
