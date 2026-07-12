package com.artisan.crust.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrderExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(OrderExpiryScheduler.class);

    private final OrderService orderService;

    public OrderExpiryScheduler(OrderService orderService) {
        this.orderService = orderService;
    }

    @Scheduled(fixedDelayString = "${orders.sweep-interval}")
    public void sweep() {
        int expired = orderService.expireStaleReservations();
        if (expired > 0) {
            log.info("Expired {} stale order reservation(s)", expired);
        }
    }
}
