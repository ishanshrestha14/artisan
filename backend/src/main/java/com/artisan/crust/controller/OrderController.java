package com.artisan.crust.controller;

import com.artisan.crust.dto.CreateOrderRequest;
import com.artisan.crust.dto.CreateOrderResult;
import com.artisan.crust.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateOrderResult create(@AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody CreateOrderRequest req) {
        return orderService.createOrder(Long.valueOf(jwt.getSubject()), req);
    }
}
