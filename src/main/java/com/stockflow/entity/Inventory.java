package com.stockflow.entity;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Check(constraints = "quantity_available >= 0 and quantity_reserved >= 0 and reorder_level >= 0")
public class Inventory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The unique foreign key gives each product exactly one inventory record.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(nullable = false, unique = true)
    private Product product;

    private int quantityAvailable;

    private int quantityReserved;

    private int reorderLevel;

    @UpdateTimestamp
    private Instant updatedAt;

    protected Inventory() {}

    public Inventory(Product product, int quantityAvailable, int quantityReserved, int reorderLevel) {
        this.product = product;
        this.quantityAvailable = quantityAvailable;
        this.quantityReserved = quantityReserved;
        this.reorderLevel = reorderLevel;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public int getQuantityAvailable() {
        return quantityAvailable;
    }

    public int getQuantityReserved() {
        return quantityReserved;
    }

    public int getReorderLevel() {
        return reorderLevel;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void addStock(int quantity) {
        quantityAvailable += quantity;
    }

    public void removeStock(int quantity) {
        quantityAvailable -= quantity;
    }

    public void reserve(int quantity) {
        quantityAvailable -= quantity;
        quantityReserved += quantity;
    }

    public void release(int quantity) {
        quantityReserved -= quantity;
        quantityAvailable += quantity;
    }
}
