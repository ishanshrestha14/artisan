package com.artisan.crust.repository;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Product;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class StockReservationTest extends AbstractIntegrationTest {

    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;

    private long productId;

    @BeforeEach
    void setup() {
        products.deleteAll();
        categories.deleteAll();
        Category c = new Category();
        c.setName("C");
        c.setSlug("c-stock");
        c = categories.save(c);
        Product p = new Product();
        p.setName("Limited");
        p.setSlug("limited-stock");
        p.setPrice(new BigDecimal("10.00"));
        p.setCategory(c);
        p.setStockQuantity(1);
        productId = products.save(p).getId();
    }

    @AfterEach
    void teardown() {
        products.deleteAll();
        categories.deleteAll();
    }

    @Test
    void reserveSucceedsThenFailsWhenExhausted() {
        assertThat(products.reserveStock(productId, 1)).isEqualTo(1);
        assertThat(products.reserveStock(productId, 1)).isEqualTo(0);
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isZero();
    }

    @Test
    void releaseRestoresStock() {
        products.reserveStock(productId, 1);
        assertThat(products.releaseStock(productId, 1)).isEqualTo(1);
        assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isEqualTo(1);
    }

    @Test
    void concurrentReservationsNeverOversellTheLastUnit() throws Exception {
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            var tasks = IntStream.range(0, threads)
                    .<Callable<Integer>>mapToObj(i -> () -> products.reserveStock(productId, 1))
                    .toList();
            long winners = pool.invokeAll(tasks).stream()
                    .map(StockReservationTest::get)
                    .filter(r -> r == 1)
                    .count();
            assertThat(winners).isEqualTo(1);
            assertThat(products.findById(productId).orElseThrow().getStockQuantity()).isZero();
        } finally {
            pool.shutdownNow();
        }
    }

    private static int get(Future<Integer> f) {
        try {
            return f.get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
