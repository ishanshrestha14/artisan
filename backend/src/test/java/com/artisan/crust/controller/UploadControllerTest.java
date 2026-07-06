package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class UploadControllerTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void presignEndpointReturnsUrls() throws Exception {
        mvc.perform(post("/api/v1/admin/uploads/presign")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/jpeg\",\"originalFileName\":\"a.jpg\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectKey").exists())
                .andExpect(jsonPath("$.uploadUrl").exists())
                .andExpect(jsonPath("$.publicUrl").exists())
                .andExpect(jsonPath("$.expiresInSeconds").value(300));
    }

    @Test
    void presignRejectsBadContentTypeWith400() throws Exception {
        mvc.perform(post("/api/v1/admin/uploads/presign")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"application/pdf\"}"))
                .andExpect(status().isBadRequest());
    }
}
