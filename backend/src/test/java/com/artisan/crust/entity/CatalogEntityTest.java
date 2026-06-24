package com.artisan.crust.entity;

import com.artisan.crust.AbstractIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class CatalogEntityTest extends AbstractIntegrationTest {

    @Autowired
    EntityManager em;

    @Test
    void persistsCategoryProductAndImageGraph() {
        Category category = new Category();
        category.setName("Sourdough");
        category.setSlug("sourdough");
        em.persist(category);

        Product product = new Product();
        product.setName("Country Loaf");
        product.setSlug("country-loaf");
        product.setPrice(new BigDecimal("450.00"));
        product.setStockQuantity(12);
        product.setCategory(category);
        em.persist(product);

        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setUrl("https://r2.example/country-loaf-1.jpg");
        image.setPrimary(true);
        em.persist(image);

        em.flush();
        em.refresh(product);

        assertThat(category.getId()).isNotNull();
        assertThat(product.getId()).isNotNull();
        assertThat(image.getId()).isNotNull();
        assertThat(product.getCurrency()).isEqualTo("NPR");
        assertThat(product.isActive()).isTrue();
        assertThat(product.getCreatedAt()).isNotNull();
    }
}
