package com.selassies.table.controller;

import com.selassies.table.dto.TableRequest;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.service.TableService;
import com.selassies.table.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/tables")
public class TableController {

    private final TableService service;

    public TableController(TableService service) { this.service = service; }

    @Operation(summary = "List tables")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All tables.",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = TableResponse.class))))
    })
    @GetMapping
    public List<TableResponse> list() { return service.list(); }

    @Operation(summary = "Get one table")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The table.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = TableResponse.class))),
            @ApiResponse(responseCode = "404", description = "No table with this id.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping("/{id}")
    public TableResponse get(@PathVariable Long id) { return service.get(id); }

    @Operation(summary = "Add a table")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Table created. Location points at the new table.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = TableResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid body. fields lists each bad field.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PostMapping
    public ResponseEntity<TableResponse> create(@Valid @RequestBody TableRequest request) {
        TableResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Change a table")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated table.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = TableResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid body. fields lists each bad field.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No table with this id.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PutMapping("/{id}")
    public TableResponse update(@PathVariable Long id, @Valid @RequestBody TableRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Remove a table")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Table deleted. No body."),
            @ApiResponse(responseCode = "404", description = "No table with this id.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
