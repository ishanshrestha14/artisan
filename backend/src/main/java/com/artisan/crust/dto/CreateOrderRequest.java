package com.artisan.crust.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateOrderRequest(
        @NotEmpty(message = "at least one item is required")
        @Valid
        List<Line> items) {

    public record Line(
            @NotNull Long productId,
            @NotNull @Min(1) Integer quantity) {
    }
}
