package com.artisan.crust.payment;

import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentCreateParams;

public class StripePaymentGateway implements PaymentGateway {

    public StripePaymentGateway(String secretKey) {
        com.stripe.Stripe.apiKey = secretKey;
    }

    @Override
    public PaymentIntentResult createPaymentIntent(long orderId, long amountMinor, String currency) {
        try {
            PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                    .setAmount(amountMinor)
                    .setCurrency(currency)
                    .putMetadata("orderId", String.valueOf(orderId))
                    .setAutomaticPaymentMethods(
                            PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                    .setEnabled(true)
                                    .build())
                    .build();
            PaymentIntent intent = PaymentIntent.create(params);
            return new PaymentIntentResult(intent.getId(), intent.getClientSecret());
        } catch (StripeException e) {
            throw new IllegalStateException("Failed to create Stripe PaymentIntent", e);
        }
    }

    @Override
    public void cancelPaymentIntent(String paymentIntentId) {
        if (paymentIntentId == null) {
            return;
        }
        try {
            PaymentIntent intent = PaymentIntent.retrieve(paymentIntentId);
            if ("requires_payment_method".equals(intent.getStatus())
                    || "requires_confirmation".equals(intent.getStatus())
                    || "requires_action".equals(intent.getStatus())
                    || "processing".equals(intent.getStatus())) {
                intent.cancel();
            }
        } catch (StripeException e) {
            // Best-effort: intent may already be canceled/succeeded. Do not fail the sweep.
        }
    }
}
