package com.artisan.crust.controller;

import com.artisan.crust.payment.StripeEvent;
import com.artisan.crust.payment.StripeWebhookVerifier;
import com.artisan.crust.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/stripe")
public class StripeWebhookController {

    private final StripeWebhookVerifier verifier;
    private final OrderService orderService;

    public StripeWebhookController(StripeWebhookVerifier verifier, OrderService orderService) {
        this.verifier = verifier;
        this.orderService = orderService;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> handle(@RequestBody String payload,
                                       @RequestHeader("Stripe-Signature") String signature) {
        StripeEvent event = verifier.verify(payload, signature); // throws IllegalArgumentException -> 400
        orderService.handleStripeEvent(event);
        return ResponseEntity.ok().build();
    }
}
