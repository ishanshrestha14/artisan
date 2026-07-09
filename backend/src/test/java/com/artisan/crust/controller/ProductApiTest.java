package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class ProductApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;
    @Autowired com.artisan.crust.repository.OrderRepository orders;

    private long categoryId;

    @BeforeEach
    void setup() {
        // orders cascade order_items; clear them before products (FK RESTRICT).
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        Category c = new Category();
        c.setName("Breads");
        c.setSlug("breads");
        categoryId = categories.save(c).getId();
    }

    private String createProduct(String name, String price) throws Exception {
        return mvc.perform(post("/api/v1/admin/products")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"price\":" + price
                                + ",\"categoryId\":" + categoryId + ",\"stockQuantity\":5}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void createGeneratesSlugAndDefaultsCurrency() throws Exception {
        mvc.perform(post("/api/v1/admin/products")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Country Loaf\",\"price\":450.00,\"categoryId\":"
                                + categoryId + ",\"stockQuantity\":10}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("country-loaf"))
                .andExpect(jsonPath("$.currency").value("NPR"));
    }

    @Test
    void createWithUnknownCategoryReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/products")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":1.00,\"categoryId\":99999,\"stockQuantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void negativePriceReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/products")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":-1,\"categoryId\":" + categoryId + ",\"stockQuantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicDetailBySlugReturnsCategoryAndImages() throws Exception {
        createProduct("Baguette", "200.00");
        mvc.perform(get("/api/v1/products/baguette"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Baguette"))
                .andExpect(jsonPath("$.category.slug").value("breads"))
                .andExpect(jsonPath("$.images").isArray());
    }

    @Test
    void publicListSupportsSearchAndCategoryFilter() throws Exception {
        createProduct("Rye Bread", "300.00");
        createProduct("Olive Focaccia", "350.00");

        mvc.perform(get("/api/v1/products").param("q", "rye"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Rye Bread"));

        mvc.perform(get("/api/v1/products").param("categorySlug", "breads"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void softDeletedProductHiddenFromPublicListAndDetail() throws Exception {
        String body = createProduct("Pretzel", "120.00");
        long id = com.jayway.jsonpath.JsonPath.parse(body).read("$.id", Integer.class);

        mvc.perform(delete("/api/v1/admin/products/" + id).with(adminJwt())).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/products/pretzel")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/products")).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/products").with(adminJwt())).andExpect(jsonPath("$.totalElements").value(1));
    }
}
