package com.artisan.crust.dto;

public record CreateOrderResult(OrderResponse order, String clientSecret) {
}
