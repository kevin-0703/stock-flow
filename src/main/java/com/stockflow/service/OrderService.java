package com.stockflow.service;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.entity.*;
import com.stockflow.exception.ApiException;
import com.stockflow.mapper.ApiMapper;
import com.stockflow.repository.CustomerOrderRepository;
import com.stockflow.repository.ProductRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrderService {
    private final CustomerOrderRepository orders;
    private final ProductRepository products;
    private final InventoryService inventory;
    private final EventService events;

    public OrderService(CustomerOrderRepository orders, ProductRepository products,
                        InventoryService inventory, EventService events) {
        this.orders = orders;
        this.products = products;
        this.inventory = inventory;
        this.events = events;
    }

    @Transactional
    public OrderResponse create(OrderRequest request) {
        CustomerOrder order = new CustomerOrder("SF-" + UUID.randomUUID(),
                request.customerName().strip(), request.customerEmail().strip().toLowerCase(Locale.ROOT),
                OrderStatus.PENDING, BigDecimal.ZERO);
        // Consolidate repeated products and acquire locks in ID order to avoid deadlocks.
        Map<Long, Integer> quantities = new TreeMap<>();
        for (LineRequest item : request.items()) {
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }
        quantities.forEach((id, quantity) -> {
            Product product = products.lockById(id).orElseThrow(() -> ApiException.notFound("Product", id));
            order.addItem(product, quantity);
        });
        orders.saveAndFlush(order);
        events.enqueue(EventType.ORDER_CREATED, order, null);
        return ApiMapper.order(order);
    }

    public OrderResponse get(Long id) {
        return ApiMapper.order(orders.findById(id).orElseThrow(() -> ApiException.notFound("Order", id)));
    }

    public OrderResponse getByNumber(String orderNumber) {
        return ApiMapper.order(orders.findByOrderNumber(orderNumber)
                .orElseThrow(() -> ApiException.notFound("Order", orderNumber)));
    }

    public PageResponse<OrderResponse> list(OrderStatus status, String email, LocalDate start, LocalDate end,
                                            int page, int size) {
        if (start != null && end != null && start.isAfter(end)) {
            throw ApiException.invalid("startDate must be on or before endDate");
        }
        Specification<CustomerOrder> filter = Specification.unrestricted();
        if (status != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (email != null && !email.isBlank()) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("customerEmail"),
                    email.strip().toLowerCase(Locale.ROOT)));
        }
        if (start != null) {
            filter = filter.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"),
                    start.atStartOfDay().toInstant(ZoneOffset.UTC)));
        }
        if (end != null) {
            filter = filter.and((root, query, cb) -> cb.lessThan(root.get("createdAt"),
                    end.atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(86_400)));
        }
        return PageResponse.of(orders.findAll(filter, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"))).map(ApiMapper::order));
    }

    @Transactional
    public OrderResponse cancel(Long id) {
        CustomerOrder order = lock(id);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return ApiMapper.order(order);
        }
        if (order.getStatus() == OrderStatus.REJECTED) {
            throw ApiException.conflict("Rejected orders cannot be cancelled");
        }
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            Map<Long, Integer> quantities = quantities(order);
            stockByProduct(quantities).forEach((productId, stock) -> {
                int quantity = quantities.get(productId);
                stock.release(quantity);
                inventory.record(stock, MovementType.RELEASE, quantity, "Cancelled " + order.getOrderNumber());
            });
        }
        order.changeStatus(OrderStatus.CANCELLED);
        events.enqueue(EventType.ORDER_CANCELLED, order, null);
        orders.flush();
        return ApiMapper.order(order);
    }

    @Transactional
    public void processCreated(UUID eventId, Long orderId) {
        EventRecord created = events.lock(eventId);
        if (created.getEventType() != EventType.ORDER_CREATED || !created.getOrderId().equals(orderId)) {
            throw new IllegalArgumentException("Event does not match stored order");
        }
        if (created.getStatus() == EventStatus.PROCESSED || created.getStatus() == EventStatus.FAILED) {
            return;
        }

        CustomerOrder order = lock(orderId);
        if (order.getStatus() == OrderStatus.PENDING) {
            reserveOrReject(order);
        }
        created.changeStatus(EventStatus.PROCESSED, null);
    }

    private void reserveOrReject(CustomerOrder order) {
        Map<Long, Integer> quantities = quantities(order);
        Map<Long, Inventory> stocks = stockByProduct(quantities);
        for (var item : quantities.entrySet()) {
            if (stocks.get(item.getKey()).getQuantityAvailable() < item.getValue()) {
                order.changeStatus(OrderStatus.REJECTED);
                events.enqueue(EventType.ORDER_REJECTED, order, "Insufficient stock for product " + item.getKey());
                return;
            }
        }

        quantities.forEach((productId, quantity) -> {
            Inventory stock = stocks.get(productId);
            stock.reserve(quantity);
            inventory.record(stock, MovementType.RESERVATION, quantity, "Reserved for " + order.getOrderNumber());
        });
        order.changeStatus(OrderStatus.CONFIRMED);
        events.enqueue(EventType.ORDER_CONFIRMED, order, null);
    }

    private CustomerOrder lock(Long id) {
        return orders.lockById(id).orElseThrow(() -> ApiException.notFound("Order", id));
    }

    private Map<Long, Integer> quantities(CustomerOrder order) {
        Map<Long, Integer> quantities = new TreeMap<>();
        order.getItems().forEach(item -> quantities.merge(item.getProduct().getId(), item.getQuantity(), Integer::sum));
        return quantities;
    }

    private Map<Long, Inventory> stockByProduct(Map<Long, Integer> quantities) {
        Map<Long, Inventory> stocks = new TreeMap<>();
        quantities.keySet().forEach(id -> stocks.put(id, inventory.lock(id)));
        return stocks;
    }
}
