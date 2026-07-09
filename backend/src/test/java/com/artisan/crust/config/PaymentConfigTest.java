package com.artisan.crust.config;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.payment.PaymentGateway;
import com.artisan.crust.payment.StripeWebhookVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentConfigTest extends AbstractIntegrationTest {

    @Autowired PaymentGateway paymentGateway;
    @Autowired StripeWebhookVerifier verifier;
    @Autowired StripeProperties stripeProperties;
    @Autowired OrderProperties orderProperties;

    @Test
    void beansWireAndDefaultsBind() {
        assertThat(paymentGateway).isNotNull();
        assertThat(verifier).isNotNull();
        assertThat(stripeProperties.currency()).isEqualTo("usd");
        assertThat(orderProperties.reservationTtl()).isEqualTo(Duration.ofMinutes(30));
    }
}
