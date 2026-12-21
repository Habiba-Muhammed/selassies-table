package com.selassies.table.controller;

import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.dto.TableReservationRequest;
import com.selassies.table.service.ReservationService;
import com.selassies.table.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/tables/{tableId}/reservations")
public class TableReservationController {

    private final ReservationService service;

    public TableReservationController(ReservationService service) { this.service = service; }

    @Operation(summary = "Reserve a table",
            description = "Books the table for the given date and time. Retry safely: send the same "
                    + "Idempotency-Key and body and the original reservation is returned, with nothing created twice.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Reservation created. Location points at the new reservation.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ReservationResponse.class))),
            @ApiResponse(responseCode = "200", description = "Same Idempotency-Key and body as an earlier successful request. Returns that reservation; nothing new is created.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ReservationResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing or blank Idempotency-Key, or invalid body. fields lists each bad field.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No table with this id.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "409", description = "The table already has a reservation that overlaps this slot. Nothing is stored for the key, so the same key can be retried for another time.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "422", description = "This Idempotency-Key was already used for a different table or body.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PostMapping
    public ResponseEntity<ReservationResponse> book(
            @PathVariable Long tableId,
            @Parameter(in = ParameterIn.HEADER, required = true,
                    description = "Client-generated unique key for this booking attempt, e.g. a UUID. Reuse it only when retrying the same booking.")
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = "application/json",
                    examples = @io.swagger.v3.oas.annotations.media.ExampleObject(name = "Dinner for three",
                            value = "{\"date\":\"2026-12-24\",\"time\":\"19:30\",\"partySize\":3,"
                                    + "\"guestName\":\"Yaa Boateng\",\"phone\":\"0209988776\"}")))
            @Valid @RequestBody TableReservationRequest request) {
        ReservationService.BookingOutcome outcome = service.bookTable(tableId, idempotencyKey, request);
        if (!outcome.created()) {
            return ResponseEntity.ok(outcome.reservation());
        }
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/reservations/{id}").buildAndExpand(outcome.reservation().id()).toUri();
        return ResponseEntity.created(location).body(outcome.reservation());
    }
}
