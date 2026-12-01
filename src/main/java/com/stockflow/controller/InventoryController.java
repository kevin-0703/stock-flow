package com.stockflow.controller;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import java.util.List;

import static com.stockflow.controller.ApiDocumentation.*;

@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory")
@ApiDocumentation
public class InventoryController {
    private final InventoryService service;

    public InventoryController(InventoryService service) {
        this.service = service;
    }

    @Operation(summary = "List inventory", description = "Returns stock, reservations and reorder levels.")
    @ApiResponse(responseCode = "200", description = "List inventory", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "[" + INVENTORY + "]")))
    @GetMapping
    public List<InventoryResponse> list() {
        return service.list();
    }

    @Operation(summary = "Get an inventory record", description = "Use an inventory ID from the inventory list.")
    @ApiResponse(responseCode = "200", description = "Get an inventory record", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = INVENTORY)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/{id}")
    public InventoryResponse get(@Parameter(description = "Inventory record ID", example = "1") @PathVariable @Positive Long id) {
        return service.get(id);
    }

    @Operation(summary = "Add stock", description = "Adds available units and records a STOCK_IN movement.")
    @ApiResponse(responseCode = "200", description = "Add stock", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = INVENTORY)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @ApiDocumentation.Conflict
    @PostMapping("/stock-in")
    public InventoryResponse stockIn(@Valid @RequestBody StockRequest request) {
        return service.stockIn(request);
    }

    @Operation(summary = "Remove stock", description = "Removes available units and records a STOCK_OUT movement.")
    @ApiResponse(responseCode = "200", description = "Remove stock", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = INVENTORY)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @ApiDocumentation.Conflict
    @PostMapping("/stock-out")
    public InventoryResponse stockOut(@Valid @RequestBody StockRequest request) {
        return service.stockOut(request);
    }

    @Operation(summary = "List inventory movements", description = "Returns stock adjustments, reservations and releases from newest to oldest.")
    @ApiResponse(responseCode = "200", description = "List inventory movements", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "[" + MOVEMENT + "]")))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/{id}/movements")
    public List<MovementResponse> movements(@Parameter(description = "Inventory record ID", example = "1") @PathVariable @Positive Long id) {
        return service.movements(id);
    }
}
