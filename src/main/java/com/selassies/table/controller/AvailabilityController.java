package com.selassies.table.controller;

import com.selassies.table.dto.AvailabilityResponse;
import com.selassies.table.exception.InvalidParameterException;
import com.selassies.table.service.ReservationService;
import com.selassies.table.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

@RestController
@RequestMapping("/api/tables/{tableId}/availability")
public class AvailabilityController {

    private final ReservationService service;

    public AvailabilityController(ReservationService service) { this.service = service; }

    @Operation(summary = "Check whether a table is free at a time",
            description = "Read-only: books nothing. A free result can be taken by another booking before you book, "
                    + "so POST /api/tables/{tableId}/reservations still performs its own check.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Whether the table is free for the configured duration from this start time.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AvailabilityResponse.class))),
            @ApiResponse(responseCode = "400", description = "date or time is missing or not in the expected format. fields names the parameter.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No table with this id.",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping
    public AvailabilityResponse check(
            @PathVariable Long tableId,
            @Parameter(description = "Date, ISO format YYYY-MM-DD.") @RequestParam String date,
            @Parameter(description = "Start time, 24-hour HH:mm.") @RequestParam String time) {
        return service.availability(tableId, parseDate(date), parseTime(time));
    }

    private static LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new InvalidParameterException("date", "must be YYYY-MM-DD");
        }
    }

    private static LocalTime parseTime(String value) {
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new InvalidParameterException("time", "must be HH:mm");
        }
    }
}
