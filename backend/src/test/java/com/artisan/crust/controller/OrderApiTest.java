package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.OrderStatus;
import com.artisan.crust.entity.PaymentStatus;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.payment.PaymentGateway;
import com.artisan.crust.payment.PaymentIntentResult;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class OrderApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired OrderRepository orders;

    @MockBean PaymentGateway paymentGateway;

    private long userId;
    private long productId;

    // FK-safe teardown so leftover orders don't block user-deleting tests (AuthApiTest,
    // SecurityRulesTest) that share the singleton Postgres container. orders cascades
    // order_items; delete in dependency order.
    @org.junit.jupiter.api.AfterEach
    void cleanup() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();
    }

    @BeforeEach
    void setup() {
        cleanup();

        User u = new User();
        u.setEmail("buyer@t.local");
        u.setPasswordHash("x");
        u.setRole(Role.CUSTOMER);
        userId = users.save(u).getId();

        Category c = new Category();
        c.setName("Breads");
        c.setSlug("breads-order");
        c = categories.save(c);

        Product p = new Product();
        p.setName("Sourdough");
        p.setSlug("sourdough-order");
        p.setPrice(new BigDecimal("400.00"));
        p.setCategory(c);
        p.setStockQuantity(3);
        productId = products.save(p).getId();

        when(paymentGateway.createPaymentIntent(anyLong(), anyLong(), anyString()))
                .thenReturn(new PaymentIntentResult("pi_test_123", "pi_test_123_secret"));
    }

    private RequestPostProcessor customerJwt(long id) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.subject(String.valueOf(id))
                        .claim("email", "buyer@t.local")
                        .claim("role", "CUSTOMER"))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    @Test
    void createOrderReservesStockSnapshotsPriceAndReturnsClientSecret() throws Exception {
        mvc.perform(post("/api/v1/orders")
                        .with(customerJwt(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"quantity\":2}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.status").value("PENDING"))
                .andExpect(jsonPath("$.order.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.order.totalAmount").value(800.00))
                .andExpect(jsonPath("$.order.items[0].unitPrice").value(400.00))
                .andExpect(jsonPath("$.order.items[0].productName").value("Sourdough"))
                .andExpect(jsonPath("$.clientSecret").value("pi_test_123_secret"));

        // stock reserved 3 -> 1
        org.assertj.core.api.Assertions.assertThat(
                products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(1);
    }

    @Test
    void insufficientStockReturns409AndReservesNothing() throws Exception {
        mvc.perform(post("/api/v1/orders")
                        .with(customerJwt(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"quantity\":99}]}"))
                .andExpect(status().isConflict());

        org.assertj.core.api.Assertions.assertThat(
                products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(orders.count()).isZero();
    }

    @Test
    void emptyItemsReturns400() throws Exception {
        mvc.perform(post("/api/v1/orders")
                        .with(customerJwt(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateProductIdReturns400() throws Exception {
        mvc.perform(post("/api/v1/orders")
                        .with(customerJwt(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"quantity\":1},"
                                + "{\"productId\":" + productId + ",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedReturns401() throws Exception {
        mvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"quantity\":1}]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void stripeFailureRollsBackReservation() throws Exception {
        when(paymentGateway.createPaymentIntent(anyLong(), anyLong(), anyString()))
                .thenThrow(new IllegalStateException("stripe down"));

        mvc.perform(post("/api/v1/orders")
                        .with(customerJwt(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"quantity\":2}]}"))
                .andExpect(status().isInternalServerError());

        org.assertj.core.api.Assertions.assertThat(
                products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(orders.count()).isZero();
    }
}
