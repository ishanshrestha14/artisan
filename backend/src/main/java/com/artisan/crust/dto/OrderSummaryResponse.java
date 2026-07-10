package com.artisan.crust.dto;

import com.artisan.crust.entity.Order;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSummaryResponse(
        Long id,
        String status,
        String paymentStatus,
        BigDecimal totalAmount,
        String currency,
        int itemCount,
        Instant createdAt) {

    public static OrderSummaryResponse from(Order o) {
        return new OrderSummaryResponse(
                o.getId(),
                o.getStatus().name(),
                o.getPaymentStatus().name(),
                o.getTotalAmount(),
                o.getCurrency(),
                o.getItems().size(),
                o.getCreatedAt());
    }
}
