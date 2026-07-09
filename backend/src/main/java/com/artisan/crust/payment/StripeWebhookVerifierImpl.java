package com.artisan.crust.payment;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.net.Webhook;

public class StripeWebhookVerifierImpl implements StripeWebhookVerifier {

    private final String webhookSecret;

    public StripeWebhookVerifierImpl(String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    @Override
    public StripeEvent verify(String payload, String signatureHeader) {
        Event event;
        try {
            event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);
        } catch (SignatureVerificationException e) {
            throw new IllegalArgumentException("Invalid Stripe webhook signature");
        }
        String paymentIntentId = event.getDataObjectDeserializer().getObject()
                .filter(PaymentIntent.class::isInstance)
                .map(o -> ((PaymentIntent) o).getId())
                .orElse(null);
        return new StripeEvent(event.getType(), paymentIntentId);
    }
}
