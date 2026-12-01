package com.stockflow.controller;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import com.stockflow.service.InventoryService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static com.stockflow.controller.ApiDocumentation.*;

// A REST controller maps HTTP routes to service calls and writes response DTOs as JSON.
@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products")
@ApiDocumentation
public class ProductController {
    private final ProductService service;
    private final InventoryService inventory;

    public ProductController(ProductService service, InventoryService inventory) {
        this.service = service;
        this.inventory = inventory;
    }

    @Operation(summary = "Create a product", description = "Creates a unique SKU and an inventory record with zero stock.")
    @ApiResponse(responseCode = "201", description = "Create a product", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = PRODUCT)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Conflict
    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        // RequestBody binds the incoming JSON to a DTO before validation.
        ProductResponse saved = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/products/" + saved.id())).body(saved);
    }

    @Operation(summary = "List and filter products", description = "Try ?category=Electronics&minPrice=100 or ?keyword=keyboard&page=0&size=5. Filters combine.")
    @ApiResponse(responseCode = "200", description = "List and filter products", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{\"items\":[" + PRODUCT + "],\"page\":0,\"size\":20,\"totalElements\":1,\"totalPages\":1}")))
    @ApiDocumentation.Invalid
    @GetMapping
    public PageResponse<ProductResponse> list(
            @Parameter(description = "Category, ignoring case", example = "Electronics")
            @RequestParam(required = false) @Size(max = 80) String category,
            @Parameter(description = "Text in the name, description or SKU", example = "keyboard")
            @RequestParam(required = false) @Size(max = 120) String keyword,
            @Parameter(description = "Inclusive minimum price", example = "100")
            @RequestParam(required = false) @PositiveOrZero BigDecimal minPrice,
            @Parameter(description = "Inclusive maximum price", example = "150")
            @RequestParam(required = false) @PositiveOrZero BigDecimal maxPrice,
            @Parameter(description = "Zero-based page number", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size from 1 to 100", example = "5")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Sort by id, name, category, unitPrice or createdAt", example = "unitPrice")
            @RequestParam(defaultValue = "id") String sortBy,
            @Parameter(description = "ASC or DESC", example = "DESC")
            @RequestParam(defaultValue = "ASC") Sort.Direction direction) {
        // Request parameters change the collection returned at the same URL path.
        return service.list(category, keyword, minPrice, maxPrice, page, size, sortBy, direction);
    }

    @Operation(summary = "Get a product", description = "The ID in /products/1 identifies one product.")
    @ApiResponse(responseCode = "200", description = "Get a product", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = PRODUCT)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/{id}")
    public ProductResponse get(@Parameter(description = "Product ID", example = "1") @PathVariable @Positive Long id) {
        // A path variable supplies the resource identifier from the URL.
        return service.get(id);
    }

    @Operation(summary = "Replace product details", description = "Changes the editable product fields for this ID.")
    @ApiResponse(responseCode = "200", description = "Replace product details", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = PRODUCT)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @ApiDocumentation.Conflict
    @PutMapping("/{id}")
    public ProductResponse update(
            @Parameter(description = "Product ID", example = "1") @PathVariable @Positive Long id,
            @Valid @RequestBody ProductRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Delete an unused product", description = "Requires zero stock and no inventory history or order lines.")
    @ApiResponse(responseCode = "204", description = "Delete an unused product", content = @Content)
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @ApiDocumentation.Conflict
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Product ID", example = "1") @PathVariable @Positive Long id) {
        service.delete(id);
    }

    @Operation(summary = "Get inventory for a product", description = "Try /products/1/inventory?includeMovements=true.")
    @ApiResponse(responseCode = "200", description = "Get inventory for a product", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{\"inventory\":" + INVENTORY + ",\"movements\":[" + MOVEMENT + "]}")))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/{id}/inventory")
    public InventoryDetails inventory(
            @Parameter(description = "Product ID", example = "1") @PathVariable @Positive Long id,
            @Parameter(description = "Include movement history", example = "true")
            @RequestParam(defaultValue = "false") boolean includeMovements) {
        return inventory.forProduct(id, includeMovements);
    }
}
