package com.stockflow.dto;

import com.stockflow.entity.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;

public final class ApiModels {
    private ApiModels() {}

    @Schema(example = """
            {"name":"USB-C Monitor","description":"27-inch display","sku":"MON-27","category":"Electronics","unitPrice":249.99}
            """)
    public record ProductRequest(
            @NotBlank @Size(max = 120) @Schema(example = "USB-C Monitor") String name,
            @Size(max = 500) @Schema(example = "27-inch display") String description,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,40}") @Schema(example = "MON-27") String sku,
            @NotBlank @Size(max = 80) @Schema(example = "Electronics") String category,
            @NotNull @Positive @Digits(integer = 10, fraction = 2)
            @Schema(example = "249.99") BigDecimal unitPrice) {}

    public record ProductResponse(Long id, String name, String description, String sku,
                                  String category, BigDecimal unitPrice, Instant createdAt, Instant updatedAt) {}

    @Schema(example = """
            {"productId":1,"quantity":5,"description":"Warehouse adjustment"}
            """)
    public record StockRequest(
            @NotNull @Positive @Schema(example = "1") Long productId,
            @NotNull @Positive @Schema(example = "5") Integer quantity,
            @Size(max = 500) @Schema(example = "Warehouse adjustment") String description) {}

    public record InventoryResponse(Long id, Long productId, int quantityAvailable, int quantityReserved,
                                    int reorderLevel, Instant updatedAt) {}

    public record InventoryDetails(InventoryResponse inventory, List<MovementResponse> movements) {}

    public record MovementResponse(Long id, Long productId, MovementType movementType,
                                   int quantity, String description, Instant createdAt) {}

    public record LineRequest(
            @NotNull @Positive @Schema(example = "1") Long productId,
            @NotNull @Min(1) @Max(100000) @Schema(example = "2") Integer quantity) {}

    @Schema(example = """
            {"customerName":"Alex Morgan","customerEmail":"alex@example.com","items":[{"productId":1,"quantity":2},{"productId":2,"quantity":1}]}
            """)
    public record OrderRequest(
            @NotBlank @Size(max = 120) @Schema(example = "Alex Morgan") String customerName,
            @NotBlank @Email @Size(max = 254) @Schema(example = "alex@example.com") String customerEmail,
            @NotEmpty @Size(max = 50) List<@NotNull @Valid LineRequest> items) {}

    public record LineResponse(Long productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

    public record OrderResponse(Long id, String orderNumber, String customerName, String customerEmail,
                                @Schema(example = "PENDING") OrderStatus status, BigDecimal totalAmount,
                                Instant createdAt, Instant updatedAt, List<LineResponse> items) {}

    public record EventResponse(UUID eventId, EventType eventType, Long orderId, String orderNumber,
                                EventStatus processingStatus, Instant timestamp, String errorDescription) {}

    public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {
        public static <T> PageResponse<T> of(Page<T> page) {
            return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                    page.getTotalElements(), page.getTotalPages());
        }
    }
}
