package com.selassies.table.repository;

import com.selassies.table.dto.ReservationEventResponse;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.model.ReservationAction;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Repository
public class ReservationHistoryRepository {

    private final List<ReservationEventResponse> events = new CopyOnWriteArrayList<>();

    public ReservationHistoryRepository() {
        append(ReservationAction.CREATED, new ReservationResponse(1L, 2L, LocalDate.of(2026, 12, 12),
                LocalTime.of(19, 0), 4, "Ama Owusu", "0244000111"));
        append(ReservationAction.CREATED, new ReservationResponse(2L, 1L, LocalDate.of(2026, 12, 12),
                LocalTime.of(20, 0), 2, "Kofi Mensah", "0201234567"));
    }

    public void append(ReservationAction action, ReservationResponse snapshot) {
        events.add(new ReservationEventResponse(snapshot.id(), action, Instant.now(), snapshot));
    }

    public List<ReservationEventResponse> findByReservationId(Long reservationId) {
        return events.stream().filter(e -> e.reservationId().equals(reservationId)).toList();
    }
}
