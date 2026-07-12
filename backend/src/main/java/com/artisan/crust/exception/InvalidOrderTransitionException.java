package com.artisan.crust.exception;

import com.artisan.crust.entity.OrderStatus;

public class InvalidOrderTransitionException extends RuntimeException {

    public InvalidOrderTransitionException(OrderStatus from, OrderStatus to) {
        super("Illegal order status transition: " + from + " -> " + to);
    }
}
