package com.stockflow.config;

import com.stockflow.entity.*;
import com.stockflow.repository.*;
import com.stockflow.service.EventService;
import com.stockflow.service.OrderService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "stockflow.seed", havingValue = "true")
public class DemoData implements CommandLineRunner {
    private static final String DEMO_CONFIRM = "SF-DEMO-CONFIRM";
    private final ProductRepository products;
    private final InventoryRepository inventory;
    private final InventoryMovementRepository movements;
    private final CustomerOrderRepository orders;
    private final EventService events;
    private final OrderService orderService;

    public DemoData(ProductRepository products, InventoryRepository inventory, InventoryMovementRepository movements,
                    CustomerOrderRepository orders, EventService events, OrderService orderService) {
        this.products = products;
        this.inventory = inventory;
        this.movements = movements;
        this.orders = orders;
        this.events = events;
        this.orderService = orderService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        // The demo order is the durable marker. Seed rows commit together.
        if (orders.findByOrderNumber(DEMO_CONFIRM).isPresent()) {
            return;
        }
        var catalog = List.of(
                new SeedProduct("Wireless Keyboard", "Compact wireless keyboard", "KEY-100", "Electronics", "119.99", 42),
                new SeedProduct("Optical Mouse", "USB optical mouse", "MOU-100", "Electronics", "24.50", 65),
                new SeedProduct("USB-C Hub", "Seven-port hub", "HUB-700", "Electronics", "79.00", 18),
                new SeedProduct("Office Chair", "Adjustable task chair", "CHR-200", "Furniture", "189.00", 12),
                new SeedProduct("Standing Desk", "Height-adjustable desk", "DSK-300", "Furniture", "429.00", 2),
                new SeedProduct("A4 Paper Pack", "500-sheet pack", "PPR-500", "Stationery", "8.75", 150),
                new SeedProduct("Notebook", "Ruled A5 notebook", "NOTE-100", "Stationery", "5.25", 80),
                new SeedProduct("Network Switch", "Eight-port gigabit switch", "SW-800", "Networking", "109.00", 9),
                new SeedProduct("Ethernet Cable", "Three-meter CAT6 cable", "CAT6-3", "Networking", "11.50", 34),
                new SeedProduct("Wi-Fi Router", "Dual-band wireless router", "RTR-200", "Networking", "149.00", 0),
                new SeedProduct("Cable Organizer", "Reusable cable ties", "TIE-010", "Accessories", "6.90", 25));
        List<Product> saved = catalog.stream().map(this::seedProduct).toList();

        CustomerOrder confirmed = demoOrder(DEMO_CONFIRM, "Alex Morgan", "alex@example.com");
        confirmed.addItem(saved.getFirst(), 2);
        confirmed.addItem(saved.get(1), 1);
        queue(confirmed);

        CustomerOrder rejected = demoOrder("SF-DEMO-REJECT", "Jamie Patel", "jamie@example.com");
        rejected.addItem(saved.getFirst(), 1);
        rejected.addItem(saved.get(9), 1);
        queue(rejected);

        CustomerOrder cancelled = demoOrder("SF-DEMO-CANCEL", "Taylor Chen", "taylor@example.com");
        cancelled.addItem(saved.get(5), 3);
        queue(cancelled);
        orderService.cancel(cancelled.getId());
    }

    private Product seedProduct(SeedProduct entry) {
        Product product = products.save(new Product(entry.name(), entry.description(), entry.sku(),
                entry.category(), new BigDecimal(entry.price())));
        inventory.save(new Inventory(product, entry.openingStock(), 0, 5));
        if (entry.openingStock() > 0) {
            movements.save(new InventoryMovement(product, MovementType.STOCK_IN,
                    entry.openingStock(), "Opening stock"));
        }
        return product;
    }

    private CustomerOrder demoOrder(String number, String name, String email) {
        return new CustomerOrder(number, name, email, OrderStatus.PENDING, BigDecimal.ZERO);
    }

    private void queue(CustomerOrder order) {
        orders.saveAndFlush(order);
        events.enqueue(EventType.ORDER_CREATED, order, null);
    }

    private record SeedProduct(String name, String description, String sku, String category,
                               String price, int openingStock) {}
}
