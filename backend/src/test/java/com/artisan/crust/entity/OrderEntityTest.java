package com.artisan.crust.entity;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class OrderEntityTest extends AbstractIntegrationTest {

    @Autowired OrderRepository orders;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired EntityManager em;

    @Test
    void persistsOrderWithItemsAndDbTimestamps() {
        User u = new User();
        u.setEmail("buyer@t.local");
        u.setPasswordHash("x");
        u.setRole(Role.CUSTOMER);
        u = users.save(u);

        Category c = new Category();
        c.setName("Breads");
        c.setSlug("breads-oe");
        c = categories.save(c);

        Product p = new Product();
        p.setName("Loaf");
        p.setSlug("loaf-oe");
        p.setPrice(new BigDecimal("450.00"));
        p.setCategory(c);
        p.setStockQuantity(10);
        p = products.save(p);

        Order order = new Order();
        order.setUser(u);
        order.setSubtotal(new BigDecimal("900.00"));
        order.setTotalAmount(new BigDecimal("900.00"));

        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName(p.getName());
        item.setUnitPrice(p.getPrice());
        item.setQuantity(2);
        order.addItem(item);

        Order saved = orders.saveAndFlush(order);
        em.refresh(saved);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(saved.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(saved.getCurrency()).isEqualTo("NPR");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getItems()).hasSize(1);
        assertThat(saved.getItems().get(0).getOrder()).isSameAs(saved);
    }
}
