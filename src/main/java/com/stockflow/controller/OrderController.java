package com.stockflow.controller;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import com.stockflow.entity.OrderStatus;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;

import static com.stockflow.controller.ApiDocumentation.*;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders")
@ApiDocumentation
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @Operation(summary = "Submit an order", description = "Returns PENDING and a Location URL. Follow that URL to observe Kafka processing.")
    @ApiResponse(responseCode = "202", description = "Submit an order", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = ORDER)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody OrderRequest request) {
        OrderResponse order = service.create(request);
        return ResponseEntity.accepted().location(URI.create("/api/v1/orders/" + order.id())).body(order);
    }

    @Operation(summary = "List and filter orders", description = "Try ?status=CONFIRMED or ?customerEmail=alex@example.com. Dates are inclusive in UTC.")
    @ApiResponse(responseCode = "200", description = "List and filter orders", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{\"items\":[" + ORDER + "],\"page\":0,\"size\":20,\"totalElements\":1,\"totalPages\":1}")))
    @ApiDocumentation.Invalid
    @GetMapping
    public PageResponse<OrderResponse> list(
            @Parameter(description = "Current order status", example = "CONFIRMED")
            @RequestParam(required = false) OrderStatus status,
            @Parameter(description = "Customer email", example = "alex@example.com")
            @RequestParam(required = false) @Email @Size(max = 254) String customerEmail,
            @Parameter(description = "First UTC creation date", example = "2026-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @Parameter(description = "Last UTC creation date", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @Parameter(description = "Zero-based page number", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size from 1 to 100", example = "5")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, customerEmail, startDate, endDate, page, size);
    }

    @Operation(summary = "Get an order by ID", description = "Returns the latest status, item prices and total.")
    @ApiResponse(responseCode = "200", description = "Get an order by ID", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = ORDER)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/{id}")
    public OrderResponse get(@Parameter(description = "Order ID", example = "1") @PathVariable @Positive Long id) {
        return service.get(id);
    }

    @Operation(summary = "Get an order by number", description = "Try SF-DEMO-CONFIRM for a seeded order.")
    @ApiResponse(responseCode = "200", description = "Get an order by number", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = ORDER)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/number/{orderNumber}")
    public OrderResponse getByNumber(
            @Parameter(description = "Unique order number", example = "SF-DEMO-CONFIRM")
            @PathVariable @Size(max = 50) String orderNumber) {
        return service.getByNumber(orderNumber);
    }

    @Operation(summary = "Cancel an order", description = "Cancels a pending or confirmed order. Confirmed reservations return to available stock.")
    @ApiResponse(responseCode = "200", description = "Cancel an order", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = CANCELLED)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @ApiDocumentation.Conflict
    @PatchMapping("/{id}/cancel")
    public OrderResponse cancel(@Parameter(description = "Order ID", example = "1") @PathVariable @Positive Long id) {
        return service.cancel(id);
    }
}
