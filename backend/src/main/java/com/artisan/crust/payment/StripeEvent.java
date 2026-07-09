package com.artisan.crust.payment;

/** Minimal, Stripe-SDK-free view of a webhook event the domain cares about. */
public record StripeEvent(String type, String paymentIntentId) {
}
