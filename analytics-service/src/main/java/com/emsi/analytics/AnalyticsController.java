package com.emsi.analytics;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.StoreQueryParameters;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.messaging.MessagingException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/analytics")
class AnalyticsController {
    private final StreamBridge producer;
    private final StreamsBuilderFactoryBean streamsFactory;

    AnalyticsController(StreamBridge producer, StreamsBuilderFactoryBean streamsFactory) {
        this.producer = producer;
        this.streamsFactory = streamsFactory;
    }

    @PostMapping("/visits/{page}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void visit(@PathVariable VisitPage page) {
        try {
            if (producer.send("webVisit", page.webEvent())) return;
        } catch (MessagingException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Kafka delivery failed", ex);
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Kafka delivery failed");
    }

    record PageCount(VisitPage page, long web, long demo) {}

    @GetMapping("/counts")
    List<PageCount> counts() {
        KafkaStreams streams = streamsFactory.getKafkaStreams();
        if (streams == null || streams.state() != KafkaStreams.State.RUNNING) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stream is starting");
        }
        try {
            var store = streams.store(StoreQueryParameters.fromNameAndType(VisitStream.COUNTS,
                    QueryableStoreTypes.<String, Long>keyValueStore()));
            return Arrays.stream(VisitPage.values()).map(page -> new PageCount(page,
                    Objects.requireNonNullElse(store.get(page.webEvent()), 0L),
                    Objects.requireNonNullElse(store.get(page.demoEvent()), 0L))).toList();
        } catch (InvalidStateStoreException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stream is rebalancing", ex);
        }
    }
}
