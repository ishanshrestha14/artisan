package com.artisan.crust.service;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Order;
import com.artisan.crust.entity.OrderItem;
import com.artisan.crust.entity.OrderStatus;
import com.artisan.crust.entity.PaymentStatus;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.payment.PaymentGateway;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

class OrderExpiryTest extends AbstractIntegrationTest {

    @Autowired OrderService orderService;
    @Autowired OrderRepository orders;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired UserRepository users;
    @MockBean PaymentGateway paymentGateway;

    private long productId;
    private long userId;

    @BeforeEach
    void setup() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();

        User u = new User();
        u.setEmail("sweep@t.local");
        u.setPasswordHash("x");
        u.setRole(Role.CUSTOMER);
        userId = users.save(u).getId();

        Category c = new Category();
        c.setName("C");
        c.setSlug("c-sweep");
        c = categories.save(c);
        Product p = new Product();
        p.setName("Item");
        p.setSlug("item-sweep");
        p.setPrice(new BigDecimal("100.00"));
        p.setCategory(c);
        p.setStockQuantity(5); // 2 reserved out of an original 7
        productId = products.save(p).getId();
    }

    @AfterEach
    void teardown() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();
    }

    private Order order(OrderStatus status, Instant expiresAt, String piId, int qty) {
        Order o = new Order();
        o.setUser(users.findById(userId).orElseThrow());
        o.setSubtotal(new BigDecimal("100.00"));
        o.setTotalAmount(new BigDecimal("100.00"));
        o.setStatus(status);
        o.setPaymentStatus(status == OrderStatus.PENDING ? PaymentStatus.UNPAID : PaymentStatus.PAID);
        o.setExpiresAt(expiresAt);
        o.setStripePaymentIntentId(piId);
        Product p = products.findById(productId).orElseThrow();
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName(p.getName());
        item.setUnitPrice(p.getPrice());
        item.setQuantity(qty);
        o.addItem(item);
        return orders.saveAndFlush(o);
    }

    @Test
    void expiresStalePendingReleasesStockAndCancelsIntent() {
        Order stale = order(OrderStatus.PENDING, Instant.now().minusSeconds(60), "pi_stale", 2);

        int expired = orderService.expireStaleReservations();

        assertThat(expired).isEqualTo(1);
        Order after = orders.findById(stale.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(after.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(7);
        verify(paymentGateway).cancelPaymentIntent("pi_stale");
    }

    @Test
    void leavesFreshPendingAndConfirmedUntouched() {
        order(OrderStatus.PENDING, Instant.now().plusSeconds(600), "pi_fresh", 1);
        order(OrderStatus.CONFIRMED, null, "pi_paid", 1);

        int expired = orderService.expireStaleReservations();

        assertThat(expired).isZero();
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(5);
    }
}
