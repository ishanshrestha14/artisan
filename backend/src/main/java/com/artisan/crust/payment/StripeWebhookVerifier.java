package com.artisan.crust.payment;

public interface StripeWebhookVerifier {

    /** Verifies the signature and extracts the event. Throws IllegalArgumentException if invalid. */
    StripeEvent verify(String payload, String signatureHeader);
}
