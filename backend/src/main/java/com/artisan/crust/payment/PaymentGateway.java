package com.artisan.crust.payment;

public interface PaymentGateway {

    /** Creates a PaymentIntent for the given order; amount is in the currency's minor units. */
    PaymentIntentResult createPaymentIntent(long orderId, long amountMinor, String currency);

    /** Best-effort cancel; implementations must not throw if the intent is already terminal. */
    void cancelPaymentIntent(String paymentIntentId);
}
