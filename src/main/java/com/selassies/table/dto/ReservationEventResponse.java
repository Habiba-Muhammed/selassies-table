package com.selassies.table.dto;

import com.selassies.table.model.ReservationAction;

import java.time.Instant;

public record ReservationEventResponse(Long reservationId, ReservationAction action, Instant at,
                                       ReservationResponse reservation) {}
