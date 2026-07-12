package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Order;
import com.artisan.crust.entity.OrderItem;
import com.artisan.crust.entity.OrderStatus;
import com.artisan.crust.entity.PaymentStatus;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.payment.StripeEvent;
import com.artisan.crust.payment.StripeWebhookVerifier;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class StripeWebhookApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired OrderRepository orders;
    @MockBean StripeWebhookVerifier verifier;

    private long productId;

    @BeforeEach
    void setup() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();
    }

    @AfterEach
    void teardown() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();
    }

    /** Persists a PENDING order holding a reservation, wired to a fake PaymentIntent id. */
    private Order pendingOrder(String piId, int reservedQty, int remainingStock) {
        User u = new User();
        u.setEmail(piId + "@t.local");
        u.setPasswordHash("x");
        u.setRole(Role.CUSTOMER);
        u = users.save(u);

        Category c = new Category();
        c.setName("C");
        c.setSlug("c-" + piId);
        c = categories.save(c);

        Product p = new Product();
        p.setName("Item");
        p.setSlug("item-" + piId);
        p.setPrice(new BigDecimal("100.00"));
        p.setCategory(c);
        p.setStockQuantity(remainingStock); // stock already reserved out
        p = products.save(p);
        productId = p.getId();

        Order o = new Order();
        o.setUser(u);
        o.setSubtotal(new BigDecimal("100.00"));
        o.setTotalAmount(new BigDecimal("100.00"));
        o.setStripePaymentIntentId(piId);
        o.setExpiresAt(Instant.now().plusSeconds(600));
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName(p.getName());
        item.setUnitPrice(p.getPrice());
        item.setQuantity(reservedQty);
        o.addItem(item);
        return orders.saveAndFlush(o);
    }

    private void postWebhook() throws Exception {
        mvc.perform(post("/api/v1/payments/stripe/webhook")
                        .header("Stripe-Signature", "t=1,v1=sig")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void succeededConfirmsOrderAndIsIdempotent() throws Exception {
        Order o = pendingOrder("pi_ok", 2, 8);
        when(verifier.verify(any(), any()))
                .thenReturn(new StripeEvent("payment_intent.succeeded", "pi_ok"));

        postWebhook();
        Order after = orders.findById(o.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(after.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);

        // redelivery is a no-op, stock unchanged
        postWebhook();
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(8);
    }

    @Test
    void failedCancelsOrderAndReleasesStockOnce() throws Exception {
        Order o = pendingOrder("pi_fail", 2, 8);
        when(verifier.verify(any(), any()))
                .thenReturn(new StripeEvent("payment_intent.payment_failed", "pi_fail"));

        postWebhook();
        Order after = orders.findById(o.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(after.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(10);

        // redelivery must not release stock again
        postWebhook();
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(10);
    }

    @Test
    void unknownEventTypeIsAcknowledged() throws Exception {
        pendingOrder("pi_other", 1, 9);
        when(verifier.verify(any(), any()))
                .thenReturn(new StripeEvent("payment_intent.created", "pi_other"));
        postWebhook();
        // order remains PENDING
        Order after = orders.findByStripePaymentIntentId("pi_other").orElseThrow();
        assertThat(after.getStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void succeededForAlreadyCancelledOrderIsNoOpAndLogsWarning() throws Exception {
        Order o = pendingOrder("pi_already_cancelled", 2, 8);
        o.setStatus(OrderStatus.CANCELLED);
        o.setPaymentStatus(PaymentStatus.FAILED);
        orders.saveAndFlush(o);

        when(verifier.verify(any(), any()))
                .thenReturn(new StripeEvent("payment_intent.succeeded", "pi_already_cancelled"));

        postWebhook();

        Order after = orders.findById(o.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(after.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void invalidSignatureReturns400() throws Exception {
        when(verifier.verify(any(), eq("bad")))
                .thenThrow(new IllegalArgumentException("Invalid Stripe webhook signature"));
        mvc.perform(post("/api/v1/payments/stripe/webhook")
                        .header("Stripe-Signature", "bad")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
