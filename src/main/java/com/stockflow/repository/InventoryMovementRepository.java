package com.stockflow.repository;

import com.stockflow.entity.InventoryMovement;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    List<InventoryMovement> findByProductIdOrderByCreatedAtDescIdDesc(Long productId);
    boolean existsByProductId(Long productId);
}
