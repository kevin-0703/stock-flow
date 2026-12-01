package com.stockflow;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.entity.*;
import com.stockflow.exception.ApiException;
import com.stockflow.repository.*;
import com.stockflow.service.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ServiceUnitTest {
    @Mock ProductRepository products;
    @Mock InventoryRepository inventory;
    @Mock InventoryMovementRepository movements;
    @Mock CustomerOrderRepository orders;
    @Mock InventoryService inventoryService;
    @Mock EventService events;

    ProductService productService;
    InventoryService stockService;
    OrderService orderService;

    @BeforeEach
    void setup() {
        productService = new ProductService(products, inventory, movements, orders);
        stockService = new InventoryService(products, inventory, movements);
        orderService = new OrderService(orders, products, inventoryService, events);
    }

    @Test
    void creatingAProductNormalizesSkuAndCreatesEmptyInventory() {
        when(products.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var created = productService.create(new ProductRequest("Keyboard", null, "key-1", "Electronics",
                new BigDecimal("119.99")));
        assertThat(created.sku()).isEqualTo("KEY-1");
        verify(inventory).save(argThat(stock -> stock.getQuantityAvailable() == 0
                && stock.getQuantityReserved() == 0));
    }

    @Test
    void duplicateSkuIsRejectedBeforeAnyWrites() {
        when(products.existsBySku("KEY-1")).thenReturn(true);
        assertThatThrownBy(() -> productService.create(new ProductRequest("Keyboard", null, "key-1", "Electronics",
                BigDecimal.ONE))).isInstanceOf(ApiException.class).hasMessage("SKU already exists");
        verify(products, never()).saveAndFlush(any());
        verifyNoInteractions(inventory);
    }

    @Test
    void invalidProductFiltersFailBeforeQuerying() {
        assertThatThrownBy(() -> productService.list(null, null, BigDecimal.TEN, BigDecimal.ONE,
                0, 5, "unitPrice", Sort.Direction.ASC)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> productService.list(null, null, null, null,
                0, 5, "secret", Sort.Direction.ASC)).isInstanceOf(ApiException.class);
        verifyNoInteractions(products);
    }

    @Test
    void nonPositiveStockCannotBeAdded() {
        assertThatThrownBy(() -> stockService.stockIn(new StockRequest(1L, 0, null)))
                .isInstanceOf(ApiException.class).hasMessage("Quantity must be positive");
        verifyNoInteractions(inventory, movements);
    }

    @Test
    void stockOutCannotUseReservedUnits() {
        Product product = new Product("Keyboard", null, "KEY-1", "Electronics", BigDecimal.ONE);
        Inventory stock = new Inventory(product, 1, 4, 5);
        when(products.lockById(1L)).thenReturn(Optional.of(product));
        when(inventory.lockByProductId(1L)).thenReturn(Optional.of(stock));
        assertThatThrownBy(() -> stockService.stockOut(new StockRequest(1L, 2, null)))
                .isInstanceOf(ApiException.class).hasMessage("Insufficient available stock");
        assertThat(stock.getQuantityReserved()).isEqualTo(4);
        assertThat(stock.getQuantityAvailable()).isEqualTo(1);
        verifyNoInteractions(movements);
    }

    @Test
    void orderTotalsUseDatabasePricesAndMergeRepeatedLines() {
        Product keyboard = new Product("Keyboard", null, "KEY-1", "Electronics", new BigDecimal("119.99"));
        when(products.lockById(1L)).thenReturn(Optional.of(keyboard));
        var result = orderService.create(new OrderRequest("Alex", "alex@example.com",
                List.of(new LineRequest(1L, 1), new LineRequest(1L, 2))));
        assertThat(result.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(result.totalAmount()).isEqualByComparingTo("359.97");
        assertThat(result.items()).hasSize(1);
        verify(events).enqueue(eq(EventType.ORDER_CREATED), any(CustomerOrder.class), isNull());
    }

    @Test
    void createdEventIsProcessedAtMostOnce() {
        UUID eventId = UUID.randomUUID();
        Product product = mock(Product.class);
        when(product.getId()).thenReturn(1L);
        when(product.getUnitPrice()).thenReturn(BigDecimal.ONE);
        var order = new CustomerOrder("SF-TEST", "Alex", "alex@example.com", OrderStatus.PENDING, BigDecimal.ZERO);
        order.addItem(product, 2);
        Inventory stock = new Inventory(product, 5, 0, 5);
        var event = new EventRecord(eventId, EventType.ORDER_CREATED, 20L, order.getOrderNumber(),
                EventStatus.PUBLISHED, null, Instant.now());
        when(events.lock(eventId)).thenReturn(event);
        when(orders.lockById(20L)).thenReturn(Optional.of(order));
        when(inventoryService.lock(1L)).thenReturn(stock);

        orderService.processCreated(eventId, 20L);
        orderService.processCreated(eventId, 20L);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(stock.getQuantityReserved()).isEqualTo(2);
        assertThat(stock.getQuantityAvailable()).isEqualTo(3);
        assertThat(event.getStatus()).isEqualTo(EventStatus.PROCESSED);
        verify(events).enqueue(EventType.ORDER_CONFIRMED, order, null);
    }
}
