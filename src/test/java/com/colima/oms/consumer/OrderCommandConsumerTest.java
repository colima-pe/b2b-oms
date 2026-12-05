package com.colima.oms.consumer;

import com.colima.oms.TestContracts;
import com.colima.oms.TestAuth;
import com.colima.oms.TestEnvironment;
import com.colima.oms.TestPim;
import com.colima.oms.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.requestreply.ReplyingKafkaTemplate;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.noContent;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Tag("component")
@Import({TestcontainersConfiguration.class, TestEnvironment.class, TestAuth.class})
@SpringBootTest
class OrderCommandConsumerTest {

    @RegisterExtension
    static final WireMockExtension PIM = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void pimUrl(DynamicPropertyRegistry registry) {
        registry.add("oms.clients.pim.base-url", PIM::baseUrl);
    }

    @Autowired
    ProducerFactory<Object, Object> producers;

    @Autowired
    ConsumerFactory<Object, Object> consumers;

    @Autowired
    JsonMapper json;

    private ConcurrentMessageListenerContainer<Object, Object> replies;
    private ReplyingKafkaTemplate<Object, Object, Object> bff;

    @BeforeEach
    void startFakeBff() throws InterruptedException {
        ContainerProperties properties = new ContainerProperties("oms.order-replies");
        properties.setGroupId("test-bff-" + UUID.randomUUID());
        replies = new ConcurrentMessageListenerContainer<>(consumers, properties);
        bff = new ReplyingKafkaTemplate<>(producers, replies);
        replies.start();
        bff.start();
        assertThat(bff.waitForAssignment(Duration.ofSeconds(30))).isTrue();
        PIM.stubFor(put(anyUrl()).willReturn(TestPim.reserved()));
        PIM.stubFor(post(anyUrl()).willReturn(noContent()));
    }

    @AfterEach
    void stopFakeBff() {
        bff.stop();
        replies.stop();
    }

    @Test
    void createsAndConfirmsAnOrder() throws Exception {
        String create = create(UUID.randomUUID());

        JsonNode created = send(create);
        String orderId = created.path("orderId").asString();
        assertThat(orderId).matches("CRT\\.PE\\.\\d{8}");
        assertThat(created.path("order").path("status").asString()).isEqualTo("CREATED");
        assertThat(created.path("order").path("total").decimalValue()).isEqualByComparingTo("295.00");
        // The same operation is not processed twice
        assertThat(send(create).path("orderId").asString()).isEqualTo(orderId);
        PIM.verify(1, putRequestedFor(anyUrl()));

        assertThat(send(confirm(orderId, "1.00")).path("reason").asString()).isEqualTo("AMOUNT_MISMATCH");
        JsonNode confirmed = send(confirm(orderId, "295.00"));
        assertThat(confirmed.path("confirmationId").asString()).startsWith("CNF.PE.");
        assertThat(confirmed.path("order").path("status").asString()).isEqualTo("CONFIRMED");
        PIM.verify(1, postRequestedFor(anyUrl()));
    }

    @Test
    void cancelsAnOrderAndReleasesItsStock() throws Exception {
        PIM.stubFor(delete(anyUrl()).willReturn(noContent()));
        String orderId = send(create(UUID.randomUUID())).path("orderId").asString();
        String cancel = cancel(orderId);

        JsonNode cancelled = send(cancel);

        assertThat(cancelled.path("result").asString()).isEqualTo("ACCEPTED");
        assertThat(cancelled.path("order").path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("order").path("cancellationReason").asString()).isEqualTo("REQUESTED");
        // A retry gets the same answer without releasing again
        assertThat(send(cancel).path("result").asString()).isEqualTo("ACCEPTED");
        PIM.verify(1, deleteRequestedFor(anyUrl()));
        assertThat(send(confirm(orderId, "295.00")).path("reason").asString()).isEqualTo("INVALID_STATE");
    }

    @Test
    void publishesAnEventForEachChange() throws Exception {
        try (Consumer<Object, Object> events = consumers.createConsumer("test-events-" + UUID.randomUUID(), "events")) {
            events.subscribe(List.of("oms.order-events"));
            String orderId = send(create(UUID.randomUUID())).path("orderId").asString();
            send(confirm(orderId, "295.00"));

            List<String> published = new ArrayList<>();
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                events.poll(Duration.ofMillis(200)).forEach(record -> {
                    if (orderId.equals(record.key())) {
                        published.add((String) record.value());
                    }
                });
                assertThat(published).hasSize(2);
            });
            published.forEach(TestContracts::assertMatchesEventContract);
            assertThat(published).extracting(event -> json.readTree(event).path("type").asString())
                    .containsExactly("ORDER_CREATED", "ORDER_CONFIRMED");
        }
    }

    @Test
    void answersARejectionWhenThereIsNoStock() throws Exception {
        PIM.stubFor(put(anyUrl()).willReturn(TestPim.rejected("INSUFFICIENT_STOCK")));

        JsonNode reply = send(create(UUID.randomUUID()));

        assertThat(reply.path("result").asString()).isEqualTo("REJECTED");
        assertThat(reply.path("reason").asString()).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(reply.path("order").path("status").asString()).isEqualTo("REJECTED");
    }

    @Test
    void answersAnUnknownOrderWithoutOrderData() throws Exception {
        JsonNode reply = send(confirm("CRT.PE.99999999", "295.00"));

        assertThat(reply.path("reason").asString()).isEqualTo("ORDER_NOT_FOUND");
        assertThat(reply.path("order").isNull()).isTrue();
    }

    @Test
    void sendsInvalidCommandsToTheDeadLetterTopic() {
        try (Consumer<Object, Object> deadLetters = consumers.createConsumer("test-dlt-" + UUID.randomUUID(), "dlt")) {
            deadLetters.subscribe(List.of("oms.order-commands.dlt"));
            for (String payload : List.of("not json", "{\"type\":\"OTHER\"}", "{\"type\":\"CREATE_ORDER\"}")) {
                bff.send("oms.order-commands", payload);
            }

            assertThat(KafkaTestUtils.getRecords(deadLetters, Duration.ofSeconds(30), 3).count()).isGreaterThanOrEqualTo(3);
        }
    }

    // Every command sent and every reply received must honor the contract
    private JsonNode send(String command) throws Exception {
        String type = json.readTree(command).path("type").asString();
        TestContracts.assertMatchesCommandContract(switch (type) {
            case "CREATE_ORDER" -> "CreateOrderCommand";
            case "CANCEL_ORDER" -> "CancelOrderCommand";
            default -> "ConfirmOrderCommand";
        }, command);
        ProducerRecord<Object, Object> record = new ProducerRecord<>("oms.order-commands", command);
        record.headers().add("kafka_replyTopic", "oms.order-replies".getBytes());
        Object reply = bff.sendAndReceive(record, Duration.ofSeconds(30)).get(40, TimeUnit.SECONDS).value();
        TestContracts.assertMatchesCommandContract("OrderReply", (String) reply);
        return json.readTree((String) reply);
    }

    private static String create(UUID sourceId) {
        return envelope("CREATE_ORDER", sourceId, "\"lines\":[{\"productId\":1,\"quantity\":10}]");
    }

    private static String confirm(String orderId, String amount) {
        return envelope("CONFIRM_ORDER", UUID.randomUUID(),
                "\"orderId\":\"%s\",\"payment\":{\"amount\":%s,\"currency\":\"PEN\"}".formatted(orderId, amount));
    }

    private static String cancel(String orderId) {
        return envelope("CANCEL_ORDER", UUID.randomUUID(), "\"orderId\":\"%s\"".formatted(orderId));
    }

    private static String envelope(String type, UUID sourceId, String rest) {
        return """
                {"schemaVersion":1,"type":"%s","sourceId":"%s","occurredAt":"%s","sender":"b2b-bff",
                 "countryCode":"PE","storeId":1,"siteId":2,"userId":1,%s}
                """.formatted(type, sourceId, Instant.now(), rest);
    }
}
