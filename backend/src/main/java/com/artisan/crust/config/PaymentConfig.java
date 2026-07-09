package com.artisan.crust.config;

import com.artisan.crust.payment.PaymentGateway;
import com.artisan.crust.payment.StripePaymentGateway;
import com.artisan.crust.payment.StripeWebhookVerifier;
import com.artisan.crust.payment.StripeWebhookVerifierImpl;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({StripeProperties.class, OrderProperties.class})
public class PaymentConfig {

    @Bean
    public PaymentGateway paymentGateway(StripeProperties props) {
        return new StripePaymentGateway(props.secretKey());
    }

    @Bean
    public StripeWebhookVerifier stripeWebhookVerifier(StripeProperties props) {
        return new StripeWebhookVerifierImpl(props.webhookSecret());
    }
}
