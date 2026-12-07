package dev.bum.ticket_service.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic inAppNotificationTopic(@Value("${topic.in-app-notification.name:in-app-notification}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic inAppNotificationDeadLetterTopic(
            @Value("${topic.in-app-notification.name:in-app-notification}") String name
    ) {
        return TopicBuilder.name(name + ".DLT").partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic eventQueuePolicyTopic(@Value("${topic.event-policy.name:event-queue-policy}") String name) {

        return TopicBuilder.name(name).partitions(3).replicas(1)
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_COMPACT).build();
    }

}
