package com.stockflow.mapper;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.entity.*;

public final class ApiMapper {
    private ApiMapper() {}

    public static ProductResponse product(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(), product.getSku(),
                product.getCategory(), product.getUnitPrice(), product.getCreatedAt(), product.getUpdatedAt());
    }

    public static InventoryResponse inventory(Inventory inventory) {
        return new InventoryResponse(inventory.getId(), inventory.getProduct().getId(),
                inventory.getQuantityAvailable(), inventory.getQuantityReserved(), inventory.getReorderLevel(),
                inventory.getUpdatedAt());
    }

    public static MovementResponse movement(InventoryMovement movement) {
        return new MovementResponse(movement.getId(), movement.getProduct().getId(), movement.getMovementType(),
                movement.getQuantity(), movement.getDescription(), movement.getCreatedAt());
    }

    public static OrderResponse order(CustomerOrder order) {
        var items = order.getItems().stream()
                .map(item -> new LineResponse(item.getProduct().getId(), item.getQuantity(),
                        item.getUnitPrice(), item.getSubtotal()))
                .toList();
        return new OrderResponse(order.getId(), order.getOrderNumber(), order.getCustomerName(),
                order.getCustomerEmail(), order.getStatus(), order.getTotalAmount(), order.getCreatedAt(),
                order.getUpdatedAt(), items);
    }

    public static EventResponse event(EventRecord event) {
        return new EventResponse(event.getId(), event.getEventType(), event.getOrderId(), event.getOrderNumber(),
                event.getStatus(), event.getCreatedAt(), event.getErrorDescription());
    }
}
