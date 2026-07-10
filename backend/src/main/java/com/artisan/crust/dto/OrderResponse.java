package com.artisan.crust.dto;

import com.artisan.crust.entity.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        String status,
        String paymentStatus,
        BigDecimal subtotal,
        BigDecimal totalAmount,
        String currency,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderResponse from(Order o) {
        return new OrderResponse(
                o.getId(),
                o.getStatus().name(),
                o.getPaymentStatus().name(),
                o.getSubtotal(),
                o.getTotalAmount(),
                o.getCurrency(),
                o.getItems().stream().map(OrderItemResponse::from).toList(),
                o.getCreatedAt(),
                o.getUpdatedAt());
    }
}
