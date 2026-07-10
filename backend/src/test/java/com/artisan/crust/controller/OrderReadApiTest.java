package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.payment.PaymentGateway;
import com.artisan.crust.payment.PaymentIntentResult;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class OrderReadApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired OrderRepository orders;
    @MockBean PaymentGateway paymentGateway;

    private long buyerId;
    private long otherId;
    private long productId;

    @BeforeEach
    void setup() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();

        buyerId = newUser("buyer2@t.local");
        otherId = newUser("other@t.local");

        Category c = new Category();
        c.setName("Breads");
        c.setSlug("breads-read");
        c = categories.save(c);
        Product p = new Product();
        p.setName("Baguette");
        p.setSlug("baguette-read");
        p.setPrice(new BigDecimal("200.00"));
        p.setCategory(c);
        p.setStockQuantity(50);
        productId = products.save(p).getId();

        when(paymentGateway.createPaymentIntent(anyLong(), anyLong(), anyString()))
                .thenAnswer(inv -> {
                    long orderId = inv.getArgument(0);
                    return new PaymentIntentResult("pi_read_" + orderId, "pi_read_" + orderId + "_secret");
                });
    }

    @AfterEach
    void teardown() {
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        users.deleteAll();
    }

    private long newUser(String email) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("x");
        u.setRole(Role.CUSTOMER);
        return users.save(u).getId();
    }

    private RequestPostProcessor jwtFor(long id) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.subject(String.valueOf(id)).claim("role", "CUSTOMER"))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private long placeOrder(long userId) throws Exception {
        String body = mvc.perform(post("/api/v1/orders")
                        .with(jwtFor(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.parse(body).read("$.order.id")).longValue();
    }

    @Test
    void listReturnsOnlyOwnOrders() throws Exception {
        placeOrder(buyerId);
        placeOrder(buyerId);
        placeOrder(otherId);

        mvc.perform(get("/api/v1/orders").with(jwtFor(buyerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void getOwnOrderReturnsDetail() throws Exception {
        long id = placeOrder(buyerId);
        mvc.perform(get("/api/v1/orders/" + id).with(jwtFor(buyerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) id))
                .andExpect(jsonPath("$.items[0].productName").value("Baguette"));
    }

    @Test
    void gettingAnotherUsersOrderReturns403() throws Exception {
        long id = placeOrder(buyerId);
        mvc.perform(get("/api/v1/orders/" + id).with(jwtFor(otherId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void gettingMissingOrderReturns404() throws Exception {
        mvc.perform(get("/api/v1/orders/999999").with(jwtFor(buyerId)))
                .andExpect(status().isNotFound());
    }
}
