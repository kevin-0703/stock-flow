package com.stockflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.config.DemoData;
import com.stockflow.dto.ApiModels.OrderResponse;
import com.stockflow.entity.EventStatus;
import com.stockflow.entity.EventType;
import com.stockflow.entity.OrderStatus;
import com.stockflow.kafka.KafkaTopics;
import com.stockflow.kafka.OrderEvent;
import com.stockflow.repository.CustomerOrderRepository;
import com.stockflow.repository.InventoryRepository;
import com.stockflow.repository.EventRecordRepository;
import com.stockflow.repository.ProductRepository;
import java.time.Duration;
import java.util.UUID;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:stockflow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "stockflow.outbox-delay-ms=250"
})
@AutoConfigureMockMvc
@EmbeddedKafka(kraft = true, topics = {KafkaTopics.CREATED, KafkaTopics.CONFIRMED, KafkaTopics.REJECTED,
        KafkaTopics.CANCELLED, KafkaTopics.DEAD_LETTER})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StockFlowIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserDetailsService users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventory;
    @Autowired CustomerOrderRepository orders;
    @Autowired EventRecordRepository events;
    @Autowired DemoData demoData;
    @Autowired EmbeddedKafkaBroker broker;
    @Autowired KafkaTemplate<String, String> kafka;

    @Test
    void swaggerIsPublicAndDocumentsSecurityAndErrors() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"))
                .andExpect(jsonPath("$.paths['/api/v1/products/{id}'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/products'].post.responses['401']").exists());
        mvc.perform(get("/api/v1/products")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void productCrudPersistsAndValidates() throws Exception {
        String request = """
                {"name":"Desk Lamp","description":"LED lamp","sku":"LMP-TEST","category":"Lighting","unitPrice":39.95}
                """;
        String location = mvc.perform(post("/api/v1/products").with(auth()).contentType(APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.sku").value("LMP-TEST"))
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
        long id = products.findAll().stream().filter(product -> product.getSku().equals("LMP-TEST"))
                .findFirst().orElseThrow().getId();
        assertThat(inventory.findByProductId(id)).isPresent();
        mvc.perform(get(location).with(auth())).andExpect(status().isOk())
                .andExpect(jsonPath("$.unitPrice").value(39.95));
        mvc.perform(post("/api/v1/products").with(auth()).contentType(APPLICATION_JSON).content(request))
                .andExpect(status().isConflict());
        mvc.perform(put(location).with(auth()).contentType(APPLICATION_JSON)
                        .content(request.replace("Desk Lamp", "Reading Lamp")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Reading Lamp"));
        mvc.perform(delete(location).with(auth())).andExpect(status().isNoContent());
        mvc.perform(get(location).with(auth())).andExpect(status().isNotFound());
        assertThat(inventory.findByProductId(id)).isEmpty();
        mvc.perform(post("/api/v1/products").with(auth()).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.validationErrors.name").exists());
    }

    @Test
    void productFiltersCombineAndSeedIsIdempotent() throws Exception {
        demoData.run();
        mvc.perform(get("/api/v1/products").with(auth())
                        .param("category", "electronics").param("keyword", "keyboard")
                        .param("minPrice", "100").param("maxPrice", "150"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].sku").value("KEY-100"));
        mvc.perform(get("/api/v1/products").with(auth())
                        .param("category", "Electronics").param("sortBy", "unitPrice")
                        .param("direction", "DESC").param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[0].sku").value("HUB-700"));
        mvc.perform(get("/api/v1/products").with(auth()).param("size", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/products/1/inventory").with(auth()).param("includeMovements", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.movements[0].id").exists());
    }

    @Test
    void actualKafkaFlowConfirmsOnceReleasesOnCancelAndRejectsWithoutPartialReservation() throws Exception {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(orders.findByOrderNumber("SF-DEMO-CONFIRM").orElseThrow().getStatus())
                    .isEqualTo(OrderStatus.CONFIRMED);
            assertThat(orders.findByOrderNumber("SF-DEMO-REJECT").orElseThrow().getStatus())
                    .isEqualTo(OrderStatus.REJECTED);
            assertThat(events.findAll()).anyMatch(event -> event.getEventType() == EventType.ORDER_CONFIRMED
                    && event.getStatus() == EventStatus.PUBLISHED);
        });
        int startingStock = inventory.findByProductId(1L).orElseThrow().getQuantityAvailable();
        var props = KafkaTestUtils.consumerProps("verify-" + UUID.randomUUID(), "false", broker);
        try (var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            broker.consumeFromEmbeddedTopics(consumer, true, KafkaTopics.CONFIRMED);
            OrderResponse order = submit("[{\"productId\":1,\"quantity\":1},{\"productId\":1,\"quantity\":2}]");
            assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
            assertThat(order.totalAmount()).isEqualByComparingTo("359.97");
            assertThat(order.items()).hasSize(1);
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                assertThat(orders.findById(order.id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.CONFIRMED);
                assertThat(inventory.findByProductId(1L).orElseThrow().getQuantityAvailable())
                        .isEqualTo(startingStock - 3);
            });
            var record = KafkaTestUtils.getSingleRecord(consumer, KafkaTopics.CONFIRMED, Duration.ofSeconds(20));
            assertThat(json.readValue(record.value(), OrderEvent.class).orderId()).isEqualTo(order.id());
            mvc.perform(patch("/api/v1/orders/{id}/cancel", order.id()).with(auth()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
            mvc.perform(patch("/api/v1/orders/{id}/cancel", order.id()).with(auth())).andExpect(status().isOk());
            assertThat(inventory.findByProductId(1L).orElseThrow().getQuantityAvailable()).isEqualTo(startingStock);

            OrderResponse rejected = submit("[{\"productId\":1,\"quantity\":1},{\"productId\":10,\"quantity\":1}]");
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                    assertThat(orders.findById(rejected.id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.REJECTED));
            assertThat(inventory.findByProductId(1L).orElseThrow().getQuantityAvailable()).isEqualTo(startingStock);
            mvc.perform(get("/api/v1/orders/number/{number}", rejected.orderNumber()).with(auth()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
            mvc.perform(get("/api/v1/orders").with(auth()).param("status", "REJECTED")
                            .param("customerEmail", "integration@example.com"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
            mvc.perform(get("/api/v1/events").with(auth()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].eventId").exists());
        }
    }

    @Test
    void malformedKafkaMessageReachesDeadLetterTopic() throws Exception {
        var props = KafkaTestUtils.consumerProps("dlt-verify-" + UUID.randomUUID(), "false", broker);
        try (var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            broker.consumeFromEmbeddedTopics(consumer, true, KafkaTopics.DEAD_LETTER);
            kafka.send(KafkaTopics.CREATED, "invalid", "not JSON").get();
            var record = KafkaTestUtils.getSingleRecord(consumer, KafkaTopics.DEAD_LETTER, Duration.ofSeconds(20));
            assertThat(record.value()).isEqualTo("not JSON");
        }
    }

    @Test
    void inventoryAdjustmentsPersistMovementsAndRejectNegativeStock() throws Exception {
        long productId = 11L;
        var stock = inventory.findByProductId(productId).orElseThrow();
        adjust("stock-in", productId, 5).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityAvailable").value(stock.getQuantityAvailable() + 5));
        adjust("stock-out", productId, 3).andExpect(status().isOk());
        adjust("stock-out", productId, 1000).andExpect(status().isConflict());
        adjust("stock-in", productId, 0).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/inventory/{id}/movements", stock.getId()).with(auth()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].movementType").value("STOCK_OUT"));
    }

    private org.springframework.test.web.servlet.ResultActions adjust(String action, long productId, int quantity)
            throws Exception {
        return mvc.perform(post("/api/v1/inventory/{action}", action).with(auth()).contentType(APPLICATION_JSON)
                .content("{\"productId\":" + productId + ",\"quantity\":" + quantity + "}"));
    }

    private OrderResponse submit(String items) throws Exception {
        var response = mvc.perform(post("/api/v1/orders").with(auth()).contentType(APPLICATION_JSON)
                        .content("{\"customerName\":\"Integration Test\",\"customerEmail\":\"integration@example.com\","
                                + "\"items\":" + items + "}"))
                .andExpect(status().isAccepted()).andExpect(header().exists(HttpHeaders.LOCATION))
                .andReturn().getResponse();
        return json.readValue(response.getContentAsByteArray(), OrderResponse.class);
    }

    private String generatedPassword;

    @BeforeAll
    void readGeneratedPassword() {
        // Spring Security can upgrade the stored password hash after the first successful login.
        generatedPassword = users.loadUserByUsername("user").getPassword().replaceFirst("^\\{noop}", "");
    }

    private RequestPostProcessor auth() {
        return SecurityMockMvcRequestPostProcessors.httpBasic("user", generatedPassword);
    }
}
