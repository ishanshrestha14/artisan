package com.artisan.crust.service;

import com.artisan.crust.config.StripeProperties;
import com.artisan.crust.dto.CreateOrderRequest;
import com.artisan.crust.dto.CreateOrderResult;
import com.artisan.crust.dto.OrderResponse;
import com.artisan.crust.dto.OrderSummaryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.entity.Order;
import com.artisan.crust.entity.OrderItem;
import com.artisan.crust.entity.OrderStatus;
import com.artisan.crust.entity.PaymentStatus;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.User;
import com.artisan.crust.exception.AccessForbiddenException;
import com.artisan.crust.exception.InsufficientStockException;
import com.artisan.crust.exception.InvalidOrderTransitionException;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.payment.PaymentGateway;
import com.artisan.crust.payment.PaymentIntentResult;
import com.artisan.crust.payment.StripeEvent;
import com.artisan.crust.repository.OrderRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class OrderService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(OrderService.class);

    private static final Map<OrderStatus, Set<OrderStatus>> LEGAL_TRANSITIONS = Map.of(
            OrderStatus.CONFIRMED, Set.of(OrderStatus.BAKING, OrderStatus.CANCELLED),
            OrderStatus.BAKING, Set.of(OrderStatus.READY, OrderStatus.CANCELLED),
            OrderStatus.READY, Set.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED),
            OrderStatus.PENDING, Set.of(),
            OrderStatus.COMPLETED, Set.of(),
            OrderStatus.CANCELLED, Set.of());

    private final OrderRepository orders;
    private final ProductRepository products;
    private final UserRepository users;
    private final PaymentGateway paymentGateway;
    private final StripeProperties stripeProperties;
    private final java.time.Duration reservationTtl;

    public OrderService(OrderRepository orders, ProductRepository products, UserRepository users,
                        PaymentGateway paymentGateway, StripeProperties stripeProperties,
                        com.artisan.crust.config.OrderProperties orderProperties) {
        this.orders = orders;
        this.products = products;
        this.users = users;
        this.paymentGateway = paymentGateway;
        this.stripeProperties = stripeProperties;
        this.reservationTtl = orderProperties.reservationTtl();
    }

    @Transactional
    public CreateOrderResult createOrder(Long userId, CreateOrderRequest req) {
        rejectDuplicateProducts(req);

        User user = users.findById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", userId));

        Order order = new Order();
        order.setUser(user);
        BigDecimal subtotal = BigDecimal.ZERO;

        for (CreateOrderRequest.Line line : req.items()) {
            Product product = products.findById(line.productId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Product", line.productId()));
            if (!product.isActive()) {
                throw new IllegalArgumentException("Product is not available: " + product.getName());
            }
            int reserved = products.reserveStock(product.getId(), line.quantity());
            if (reserved == 0) {
                throw new InsufficientStockException(product.getName());
            }
            OrderItem item = new OrderItem();
            item.setProduct(product);
            item.setProductName(product.getName());
            item.setUnitPrice(product.getPrice());
            item.setQuantity(line.quantity());
            order.addItem(item);
            subtotal = subtotal.add(product.getPrice().multiply(BigDecimal.valueOf(line.quantity())));
        }

        order.setSubtotal(subtotal);
        order.setTotalAmount(subtotal);
        order.setExpiresAt(Instant.now().plus(reservationTtl));

        Order saved = orders.saveAndFlush(order);

        long amountMinor = toStripeMinorUnits(saved.getTotalAmount());
        String currency = stripeProperties.currency();
        PaymentIntentResult intent = paymentGateway.createPaymentIntent(
                saved.getId(), amountMinor, currency);

        saved.setStripePaymentIntentId(intent.id());
        saved.setStripeAmountMinor(amountMinor);
        saved.setStripeCurrency(currency);

        return new CreateOrderResult(OrderResponse.from(saved), intent.clientSecret());
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderSummaryResponse> listForUser(Long userId, Pageable pageable) {
        return PagedResponse.from(
                orders.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                        .map(OrderSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public OrderResponse getForUser(Long userId, Long orderId) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> ResourceNotFoundException.of("Order", orderId));
        if (!order.getUser().getId().equals(userId)) {
            throw new AccessForbiddenException("Order does not belong to the current user");
        }
        return OrderResponse.from(order);
    }

    @Transactional
    public void handleStripeEvent(StripeEvent event) {
        if (event.paymentIntentId() == null) {
            return;
        }
        Order order = orders.findByStripePaymentIntentId(event.paymentIntentId()).orElse(null);
        if (order == null) {
            return; // event for an unknown/foreign intent — acknowledge and ignore
        }
        switch (event.type()) {
            case "payment_intent.succeeded" -> {
                int updated = orders.transitionFromPending(order.getId(), OrderStatus.CONFIRMED, PaymentStatus.PAID);
                if (updated == 0) {
                    log.warn("Stripe payment_intent.succeeded for order {} (intent {}) that was no longer PENDING (status={}). "
                            + "Customer may have been charged for a cancelled/expired order — manual reconciliation required.",
                            order.getId(), event.paymentIntentId(), order.getStatus());
                }
            }
            case "payment_intent.payment_failed", "payment_intent.canceled" -> {
                int updated = orders.transitionFromPending(
                        order.getId(), OrderStatus.CANCELLED, PaymentStatus.FAILED);
                if (updated == 1) {
                    for (OrderItem item : order.getItems()) {
                        products.releaseStock(item.getProduct().getId(), item.getQuantity());
                    }
                }
            }
            default -> {
                // ignore unrelated events
            }
        }
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderSummaryResponse> listForAdmin(OrderStatus statusFilter, Pageable pageable) {
        var page = (statusFilter == null)
                ? orders.findAllByOrderByCreatedAtDesc(pageable)
                : orders.findByStatusOrderByCreatedAtDesc(statusFilter, pageable);
        return PagedResponse.from(page.map(OrderSummaryResponse::from));
    }

    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus target) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> ResourceNotFoundException.of("Order", orderId));
        if (!LEGAL_TRANSITIONS.getOrDefault(order.getStatus(), Set.of()).contains(target)) {
            throw new InvalidOrderTransitionException(order.getStatus(), target);
        }
        order.setStatus(target);
        return OrderResponse.from(orders.saveAndFlush(order));
    }

    /** Cancels expired PENDING reservations and returns their stock. Returns how many were expired. */
    @Transactional
    public int expireStaleReservations() {
        List<Order> stale = orders.findByStatusAndExpiresAtBefore(OrderStatus.PENDING, Instant.now());
        int expired = 0;
        for (Order order : stale) {
            paymentGateway.cancelPaymentIntent(order.getStripePaymentIntentId());
            int updated = orders.transitionFromPending(
                    order.getId(), OrderStatus.CANCELLED, PaymentStatus.FAILED);
            if (updated == 1) {
                for (OrderItem item : order.getItems()) {
                    products.releaseStock(item.getProduct().getId(), item.getQuantity());
                }
                expired++;
            }
        }
        return expired;
    }

    private void rejectDuplicateProducts(CreateOrderRequest req) {
        Set<Long> seen = new HashSet<>();
        for (CreateOrderRequest.Line line : req.items()) {
            if (!seen.add(line.productId())) {
                throw new IllegalArgumentException("Duplicate productId in order: " + line.productId());
            }
        }
    }

    /** NPR total -> minor units of the Stripe currency (demo conversion). */
    private long toStripeMinorUnits(BigDecimal nprAmount) {
        return nprAmount
                .multiply(stripeProperties.nprConversionRate())
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
