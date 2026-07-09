package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.repository.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class CategoryApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CategoryRepository categories;
    @Autowired com.artisan.crust.repository.ProductRepository products;
    @Autowired com.artisan.crust.repository.OrderRepository orders;

    @BeforeEach
    void clean() {
        // FK-safe order: orders (cascades order_items) -> products -> categories.
        // The singleton test container is shared across classes, so leftover products
        // from any prior test would otherwise block categories.deleteAll() (RESTRICT).
        orders.deleteAll();
        products.deleteAll();
        categories.deleteAll();
    }

    private String create(String name) throws Exception {
        return mvc.perform(post("/api/v1/admin/categories")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void createGeneratesSlugAndReturns201() throws Exception {
        mvc.perform(post("/api/v1/admin/categories")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sourdough Breads\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("sourdough-breads"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void duplicateNameGetsSuffixedSlug() throws Exception {
        create("Pastries");
        mvc.perform(post("/api/v1/admin/categories")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Pastries\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("pastries-1"));
    }

    @Test
    void blankNameReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/categories")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
    }

    @Test
    void publicGetBySlugReturnsActiveCategory() throws Exception {
        create("Cakes");
        mvc.perform(get("/api/v1/categories/cakes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cakes"));
    }

    @Test
    void softDeleteHidesFromPublicButKeepsInAdminList() throws Exception {
        String body = create("Cookies");
        long id = com.jayway.jsonpath.JsonPath.parse(body).read("$.id", Integer.class);

        mvc.perform(delete("/api/v1/admin/categories/" + id).with(adminJwt())).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/categories/cookies")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/categories")).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/categories").with(adminJwt())).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getUnknownSlugReturns404() throws Exception {
        mvc.perform(get("/api/v1/categories/nope")).andExpect(status().isNotFound());
    }
}
