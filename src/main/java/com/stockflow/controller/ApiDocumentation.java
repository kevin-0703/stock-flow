package com.stockflow.controller;

import com.stockflow.exception.ApiError;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.*;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@ApiResponse(responseCode = "401", description = "Missing or invalid HTTP Basic credentials",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "503", description = "The database is temporarily unavailable",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
@interface ApiDocumentation {
    String PRODUCT = """
            {"id":1,"name":"Wireless Keyboard","description":"Compact wireless keyboard","sku":"KEY-100",
             "category":"Electronics","unitPrice":119.99,"createdAt":"2026-01-15T10:00:00Z","updatedAt":"2026-01-15T10:00:00Z"}
            """;
    String INVENTORY = """
            {"id":1,"productId":1,"quantityAvailable":40,"quantityReserved":2,"reorderLevel":5,
             "updatedAt":"2026-01-15T10:00:00Z"}
            """;
    String MOVEMENT = """
            {"id":1,"productId":1,"movementType":"STOCK_IN","quantity":42,"description":"Opening stock",
             "createdAt":"2026-01-15T10:00:00Z"}
            """;
    String ORDER = """
            {"id":4,"orderNumber":"SF-54ac438f-1191-4925-9590-d5690bf80885","customerName":"Alex Morgan",
             "customerEmail":"alex@example.com","status":"PENDING","totalAmount":239.98,
             "createdAt":"2026-01-15T10:00:00Z","updatedAt":"2026-01-15T10:00:00Z",
             "items":[{"productId":1,"quantity":2,"unitPrice":119.99,"subtotal":239.98}]}
            """;
    String CANCELLED = """
            {"id":4,"orderNumber":"SF-54ac438f-1191-4925-9590-d5690bf80885","customerName":"Alex Morgan",
             "customerEmail":"alex@example.com","status":"CANCELLED","totalAmount":239.98,
             "createdAt":"2026-01-15T10:00:00Z","updatedAt":"2026-01-15T10:00:08Z",
             "items":[{"productId":1,"quantity":2,"unitPrice":119.99,"subtotal":239.98}]}
            """;
    String EVENT = """
            {"eventId":"1a90dfa5-45be-4236-9225-653ab40bcc56","eventType":"ORDER_CREATED","orderId":4,
             "orderNumber":"SF-54ac438f-1191-4925-9590-d5690bf80885","processingStatus":"PROCESSED",
             "timestamp":"2026-01-15T10:00:00Z","errorDescription":null}
            """;
    String INVALID = """
            {"timestamp":"2026-01-15T10:00:00Z","status":400,"error":"Bad Request",
             "message":"Request validation failed","path":"/api/v1/inventory/stock-in",
             "validationErrors":{"quantity":"must be greater than 0"}}
            """;

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ApiResponse(responseCode = "400", description = "Invalid body, path or query parameter",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class),
                    examples = @ExampleObject(value = INVALID)))
    @interface Invalid {}

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ApiResponse(responseCode = "404", description = "The requested or referenced resource does not exist",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @interface Missing {}

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ApiResponse(responseCode = "409", description = "The operation conflicts with current data or state",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @interface Conflict {}
}
