package com.emsi.analytics;

import java.util.Properties;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.TopologyTestDriver;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class VisitStreamTest {
    @Test void separatesWebAndDemoVisitsAndIgnoresUnknownConsoleInput() {
        VisitStream stream = new VisitStream();
        StreamsBuilder builder = new StreamsBuilder();
        stream.visitCounts(builder, "visits");
        Properties config = new Properties();
        config.put(StreamsConfig.APPLICATION_ID_CONFIG, "test-visits");
        config.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        try (var driver = new TopologyTestDriver(builder.build(), config)) {
            var input = driver.createInputTopic("visits", Serdes.String().serializer(), Serdes.String().serializer());
            input.pipeInput("web:PRODUCTS");
            input.pipeInput("web:PRODUCTS");
            input.pipeInput("demo:PRODUCTS");
            input.pipeInput("web:CLIENTS");
            input.pipeInput("web:UNKNOWN");
            input.pipeInput(null, (String) null);
            var counts = driver.<String, Long>getKeyValueStore(VisitStream.COUNTS);
            assertThat(counts.get("web:PRODUCTS")).isEqualTo(2L);
            assertThat(counts.get("demo:PRODUCTS")).isEqualTo(1L);
            assertThat(counts.get("web:CLIENTS")).isEqualTo(1L);
            assertThat(counts.approximateNumEntries()).isEqualTo(3);
            assertThat(stream.sampleVisit().get()).startsWith("demo:").matches(VisitPage::accepts);
        }
    }
}
