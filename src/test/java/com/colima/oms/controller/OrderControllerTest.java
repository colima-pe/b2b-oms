package com.colima.oms.controller;

import com.colima.oms.TestAuth;
import com.colima.oms.TestEnvironment;
import com.colima.oms.TestcontainersConfiguration;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.repository.OrderRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("component")
@Import({TestcontainersConfiguration.class, TestEnvironment.class, TestAuth.class})
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderControllerTest {

    private static final String CONTRACT = "contracts/oms-orders.yaml";

    @Autowired
    MockMvc mvc;

    @Autowired
    OrderRepository orders;

    @Test
    void returnsTheOrdersOfTheStore() throws Exception {
        String orderId = order(77);

        call("/api/v1/orders?storeId=77")
                .andExpect(status().isOk())
                .andExpect(openApi().isValid(CONTRACT))
                .andExpect(jsonPath("$.items[0].orderId").value(orderId));
        call("/api/v1/orders/" + orderId + "?storeId=77")
                .andExpect(openApi().isValid(CONTRACT))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void hidesOrdersOfOtherStores() throws Exception {
        call("/api/v1/orders/" + order(77) + "?storeId=78")
                .andExpect(status().isNotFound())
                .andExpect(openApi().isValid(CONTRACT));
    }

    @Test
    void rejectsInvalidParametersAndMissingTokens() throws Exception {
        call("/api/v1/orders?storeId=0").andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/orders?storeId=1")).andExpect(status().isUnauthorized());
    }

    private String order(long storeId) {
        String orderId = orders.nextId("CRT", "PE");
        orders.insertOrder(orderId, new CreateOrderCommand(1, "CREATE_ORDER", UUID.randomUUID(), Instant.now(),
                "b2b-bff", "PE", storeId, 2, 1, List.of(new CreateOrderCommand.Line(1, 10))), "PEN", Instant.now());
        return orderId;
    }

    private ResultActions call(String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + TestAuth.bffToken()));
    }
}
