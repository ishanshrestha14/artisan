package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Product;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.ProductImageRepository;
import com.artisan.crust.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class ProductImageApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;
    @Autowired ProductImageRepository images;
    @Autowired com.artisan.crust.repository.OrderRepository orders;

    private long productId;

    @BeforeEach
    void setup() {
        // orders cascade order_items; clear them before products (FK RESTRICT).
        orders.deleteAll();
        images.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        Category c = new Category();
        c.setName("Cakes");
        c.setSlug("cakes");
        c = categories.save(c);
        Product p = new Product();
        p.setName("Choco Cake");
        p.setSlug("choco-cake");
        p.setPrice(new BigDecimal("900.00"));
        p.setStockQuantity(3);
        p.setCategory(c);
        productId = products.save(p).getId();
    }

    private long addImage(boolean primary, String url) throws Exception {
        String body = mvc.perform(post("/api/v1/admin/products/" + productId + "/images")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\",\"primary\":" + primary + ",\"sortOrder\":0}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.parse(body).read("$.id", Integer.class);
    }

    @Test
    void addImageReturns201AndAppearsInProductDetail() throws Exception {
        addImage(true, "https://cdn.example.com/a.jpg");
        mvc.perform(get("/api/v1/products/choco-cake"))
                .andExpect(jsonPath("$.images.length()").value(1))
                .andExpect(jsonPath("$.images[0].primary").value(true));
    }

    @Test
    void settingNewPrimaryClearsPreviousPrimary() throws Exception {
        long first = addImage(true, "https://cdn.example.com/a.jpg");
        long second = addImage(true, "https://cdn.example.com/b.jpg");

        // exactly one primary remains, and it is the second image
        org.assertj.core.api.Assertions.assertThat(
                images.findByProductIdAndPrimaryTrue(productId).map(i -> i.getId()).orElse(-1L))
                .isEqualTo(second);
        org.assertj.core.api.Assertions.assertThat(images.findById(first).get().isPrimary()).isFalse();
    }

    @Test
    void deleteImageRemovesItFromDetail() throws Exception {
        long id = addImage(false, "https://cdn.example.com/a.jpg");
        mvc.perform(delete("/api/v1/admin/products/" + productId + "/images/" + id).with(adminJwt()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/products/choco-cake"))
                .andExpect(jsonPath("$.images.length()").value(0));
    }

    @Test
    void addImageToUnknownProductReturns404() throws Exception {
        mvc.perform(post("/api/v1/admin/products/99999/images")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://cdn.example.com/a.jpg\",\"sortOrder\":0}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankUrlReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/products/" + productId + "/images")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\",\"sortOrder\":0}"))
                .andExpect(status().isBadRequest());
    }
}
