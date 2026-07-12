package com.artisan.crust.controller;

import com.artisan.crust.dto.CreateOrderRequest;
import com.artisan.crust.dto.CreateOrderResult;
import com.artisan.crust.dto.OrderResponse;
import com.artisan.crust.dto.OrderSummaryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Orders", description = "Customer order placement and history")
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "Create an order",
            description = "Reserves stock, creates a Stripe PaymentIntent, returns the order and client secret.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateOrderResult create(@AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody CreateOrderRequest req) {
        return orderService.createOrder(Long.valueOf(jwt.getSubject()), req);
    }

    @GetMapping
    public PagedResponse<OrderSummaryResponse> listMine(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20) Pageable pageable) {
        return orderService.listForUser(Long.valueOf(jwt.getSubject()), pageable);
    }

    @GetMapping("/{id}")
    public OrderResponse getMine(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.getForUser(Long.valueOf(jwt.getSubject()), id);
    }
}
