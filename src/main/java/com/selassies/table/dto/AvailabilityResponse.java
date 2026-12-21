package com.selassies.table.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record AvailabilityResponse(Long tableId, LocalDate date, LocalTime time, int durationMinutes, boolean available) {
}
