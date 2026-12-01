package com.stockflow.controller;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

import static com.stockflow.controller.ApiDocumentation.*;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Kafka Events")
@ApiDocumentation
public class EventController {
    private final EventService service;

    public EventController(EventService service) {
        this.service = service;
    }

    @Operation(summary = "List order events", description = "Shows persisted event history from newest to oldest.")
    @ApiResponse(responseCode = "200", description = "List order events", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{\"items\":[" + EVENT + "],\"page\":0,\"size\":20,\"totalElements\":1,\"totalPages\":1}")))
    @ApiDocumentation.Invalid
    @GetMapping
    public PageResponse<EventResponse> list(
            @Parameter(description = "Zero-based page number", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size from 1 to 100", example = "5")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(page, size);
    }

    @Operation(summary = "Get an event", description = "Inspect the processing status and any recorded failure reason.")
    @ApiResponse(responseCode = "200", description = "Get an event", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = EVENT)))
    @ApiDocumentation.Invalid
    @ApiDocumentation.Missing
    @GetMapping("/{eventId}")
    public EventResponse get(
            @Parameter(description = "Event UUID", example = "1a90dfa5-45be-4236-9225-653ab40bcc56")
            @PathVariable UUID eventId) {
        return service.get(eventId);
    }
}
