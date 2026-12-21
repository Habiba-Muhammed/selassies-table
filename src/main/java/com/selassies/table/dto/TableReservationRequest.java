package com.selassies.table.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record TableReservationRequest(
        @NotNull LocalDate date,
        @NotNull @Schema(description = "Start time, 24-hour HH:mm.", example = "19:30") LocalTime time,
        @Min(1) int partySize,
        @NotBlank String guestName,
        @NotBlank String phone) {
}
