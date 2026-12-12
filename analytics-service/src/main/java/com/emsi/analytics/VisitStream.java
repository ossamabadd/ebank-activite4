package com.emsi.analytics;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.streams.state.Stores;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
class VisitStream {
    static final String COUNTS = "visits-by-source-and-page";
    private static final Logger log = LoggerFactory.getLogger(VisitStream.class);

    @Bean
    NewTopic visitsTopic(@Value("${app.visits-topic}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }

    @Bean
    Supplier<String> sampleVisit() {
        VisitPage[] pages = VisitPage.values();
        return () -> pages[ThreadLocalRandom.current().nextInt(pages.length)].demoEvent();
    }

    @Bean
    Consumer<String> auditVisit() {
        return event -> {
            if (VisitPage.accepts(event)) log.info("Page visit received: {}", event);
        };
    }

    @Bean
    KTable<String, Long> visitCounts(StreamsBuilder builder, @Value("${app.visits-topic}") String topic) {
        return builder.stream(topic, Consumed.with(Serdes.String(), Serdes.String()))
                .filter((key, event) -> VisitPage.accepts(event))
                .groupBy((key, event) -> event, Grouped.with(Serdes.String(), Serdes.String()))
                .count(Materialized.<String, Long>as(Stores.inMemoryKeyValueStore(COUNTS))
                        .withKeySerde(Serdes.String()).withValueSerde(Serdes.Long()));
    }
}
