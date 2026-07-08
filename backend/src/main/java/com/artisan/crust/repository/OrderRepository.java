package com.artisan.crust.repository;

import com.artisan.crust.entity.Order;
import com.artisan.crust.entity.OrderStatus;
import com.artisan.crust.entity.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Page<Order> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<Order> findByStripePaymentIntentId(String stripePaymentIntentId);

    Page<Order> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<Order> findByStatusOrderByCreatedAtDesc(OrderStatus status, Pageable pageable);

    List<Order> findByStatusAndExpiresAtBefore(OrderStatus status, Instant cutoff);

    /** Race-safe forward transition used by the payment webhook. Returns rows updated (0 or 1). */
    @Modifying
    @Query("UPDATE Order o SET o.status = :to, o.paymentStatus = :payment, o.expiresAt = null "
            + "WHERE o.id = :id AND o.status = com.artisan.crust.entity.OrderStatus.PENDING")
    int transitionFromPending(@Param("id") Long id,
                              @Param("to") OrderStatus to,
                              @Param("payment") PaymentStatus payment);
}
