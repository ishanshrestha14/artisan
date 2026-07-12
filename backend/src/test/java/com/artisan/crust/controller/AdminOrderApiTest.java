package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Order;
import com.artisan.crust.entity.OrderStatus;
import com.artisan.crust.entity.PaymentStatus;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AdminOrderApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired OrderRepository orders;
    @Autowired UserRepository users;

    private long userId;

    @BeforeEach
    void setup() {
        orders.deleteAll();
        users.deleteAll();
        User u = new User();
        u.setEmail("buyer3@t.local");
        u.setPasswordHash("x");
        u.setRole(Role.CUSTOMER);
        userId = users.save(u).getId();
    }

    @AfterEach
    void teardown() {
        orders.deleteAll();
        users.deleteAll();
    }

    private long order(OrderStatus status, PaymentStatus payment) {
        User u = users.findById(userId).orElseThrow();
        Order o = new Order();
        o.setUser(u);
        o.setSubtotal(new BigDecimal("10.00"));
        o.setTotalAmount(new BigDecimal("10.00"));
        o.setStatus(status);
        o.setPaymentStatus(payment);
        return orders.save(o).getId();
    }

    @Test
    void adminListsAllAndFiltersByStatus() throws Exception {
        order(OrderStatus.CONFIRMED, PaymentStatus.PAID);
        order(OrderStatus.PENDING, PaymentStatus.UNPAID);

        mvc.perform(get("/api/v1/admin/orders").with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mvc.perform(get("/api/v1/admin/orders").param("status", "CONFIRMED").with(adminJwt()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"));
    }

    @Test
    void legalTransitionSucceeds() throws Exception {
        long id = order(OrderStatus.CONFIRMED, PaymentStatus.PAID);
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BAKING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BAKING"));
    }

    @Test
    void illegalTransitionReturns409() throws Exception {
        long id = order(OrderStatus.CONFIRMED, PaymentStatus.PAID);
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void cannotAdvancePendingDirectly() throws Exception {
        long id = order(OrderStatus.PENDING, PaymentStatus.UNPAID);
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BAKING\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void adminEndpointRequiresAdminRole() throws Exception {
        mvc.perform(get("/api/v1/admin/orders"))
                .andExpect(status().isUnauthorized());
    }
}
