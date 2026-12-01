package com.stockflow.service;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.entity.*;
import com.stockflow.exception.ApiException;
import com.stockflow.mapper.ApiMapper;
import com.stockflow.repository.*;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InventoryService {
    private final ProductRepository products;
    private final InventoryRepository inventory;
    private final InventoryMovementRepository movements;

    public InventoryService(ProductRepository products, InventoryRepository inventory,
                            InventoryMovementRepository movements) {
        this.products = products;
        this.inventory = inventory;
        this.movements = movements;
    }

    public List<InventoryResponse> list() {
        return inventory.findAll(Sort.by("id")).stream().map(ApiMapper::inventory).toList();
    }

    public InventoryResponse get(Long id) {
        return ApiMapper.inventory(find(id));
    }

    public List<MovementResponse> movements(Long id) {
        return history(find(id).getProduct().getId());
    }

    public InventoryDetails forProduct(Long productId, boolean includeMovements) {
        Inventory stock = inventory.findByProductId(productId)
                .orElseThrow(() -> ApiException.notFound("Product inventory", productId));
        return new InventoryDetails(ApiMapper.inventory(stock),
                includeMovements ? history(productId) : List.of());
    }

    @Transactional
    public InventoryResponse stockIn(StockRequest request) {
        int quantity = positiveQuantity(request);
        Inventory stock = lock(request.productId());
        // Cap the total so a later release can always fit in quantityAvailable.
        if ((long) stock.getQuantityAvailable() + stock.getQuantityReserved() + quantity > Integer.MAX_VALUE) {
            throw ApiException.conflict("Stock exceeds the maximum supported quantity");
        }
        stock.addStock(quantity);
        record(stock, MovementType.STOCK_IN, quantity, request.description());
        inventory.flush();
        return ApiMapper.inventory(stock);
    }

    @Transactional
    public InventoryResponse stockOut(StockRequest request) {
        int quantity = positiveQuantity(request);
        Inventory stock = lock(request.productId());
        if (stock.getQuantityAvailable() < quantity) {
            throw ApiException.conflict("Insufficient available stock");
        }
        stock.removeStock(quantity);
        record(stock, MovementType.STOCK_OUT, quantity, request.description());
        inventory.flush();
        return ApiMapper.inventory(stock);
    }

    // Participates in the caller's transaction so the lock covers the entire adjustment.
    @Transactional(propagation = Propagation.MANDATORY)
    public Inventory lock(Long productId) {
        // Use the same product-then-inventory lock order as product deletion.
        products.lockById(productId).orElseThrow(() -> ApiException.notFound("Product", productId));
        return inventory.lockByProductId(productId)
                .orElseThrow(() -> ApiException.notFound("Product inventory", productId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Inventory stock, MovementType type, int quantity, String description) {
        movements.save(new InventoryMovement(stock.getProduct(), type, quantity, description));
    }

    private int positiveQuantity(StockRequest request) {
        if (request.quantity() == null || request.quantity() <= 0) {
            throw ApiException.invalid("Quantity must be positive");
        }
        return request.quantity();
    }

    private Inventory find(Long id) {
        return inventory.findById(id).orElseThrow(() -> ApiException.notFound("Inventory", id));
    }

    private List<MovementResponse> history(Long productId) {
        return movements.findByProductIdOrderByCreatedAtDescIdDesc(productId).stream()
                .map(ApiMapper::movement).toList();
    }
}
