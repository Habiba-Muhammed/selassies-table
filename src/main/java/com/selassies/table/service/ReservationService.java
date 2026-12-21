package com.selassies.table.service;

import com.selassies.table.config.ReservationProperties;
import com.selassies.table.dto.AvailabilityResponse;
import com.selassies.table.dto.ReservationEventResponse;
import com.selassies.table.dto.ReservationRequest;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.dto.TableReservationRequest;
import com.selassies.table.exception.ConflictException;
import com.selassies.table.exception.InvalidIdempotencyKeyException;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.UnprocessableRequestException;
import com.selassies.table.model.Reservation;
import com.selassies.table.model.ReservationAction;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.IdempotencyRepository;
import com.selassies.table.repository.ReservationHistoryRepository;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Service
public class ReservationService {

    public record BookingOutcome(ReservationResponse reservation, boolean created) {}

    private final ReservationRepository reservations;
    private final DiningTableRepository tables;
    private final IdempotencyRepository idempotency;
    private final ReservationHistoryRepository history;
    private final ReservationProperties properties;
    private final Object bookingLock = new Object();

    public ReservationService(ReservationRepository reservations, DiningTableRepository tables,
                              IdempotencyRepository idempotency, ReservationHistoryRepository history,
                              ReservationProperties properties) {
        this.reservations = reservations;
        this.tables = tables;
        this.idempotency = idempotency;
        this.history = history;
        this.properties = properties;
    }

    public List<ReservationResponse> list(LocalDate date) {
        List<Reservation> found = date == null ? reservations.findAll() : reservations.findByDate(date);
        return found.stream().map(ReservationService::toResponse).toList();
    }

    public ReservationResponse get(Long id) { return toResponse(find(id)); }

    public List<ReservationEventResponse> historyOf(Long id) {
        List<ReservationEventResponse> events = history.findByReservationId(id);
        if (events.isEmpty()) {
            throw new NotFoundException("Reservation " + id + " not found");
        }
        return events;
    }

    public ReservationResponse create(ReservationRequest request) {
        requireTable(request.tableId());
        Reservation saved = reservations.save(new Reservation(null, request.tableId(), request.date(),
                request.time(), request.partySize(), request.guestName(), request.phone(), null));
        ReservationResponse response = toResponse(saved);
        history.append(ReservationAction.CREATED, response);
        return response;
    }

    public ReservationResponse update(Long id, ReservationRequest request) {
        find(id);
        requireTable(request.tableId());
        Reservation saved = reservations.save(new Reservation(id, request.tableId(), request.date(),
                request.time(), request.partySize(), request.guestName(), request.phone(), null));
        ReservationResponse response = toResponse(saved);
        history.append(ReservationAction.UPDATED, response);
        return response;
    }

    public AvailabilityResponse availability(Long tableId, LocalDate date, LocalTime time) {
        requireTable(tableId);
        LocalDateTime start = date.atTime(time);
        boolean free = !overlaps(tableId, start, start.plusMinutes(properties.durationMinutes()));
        return new AvailabilityResponse(tableId, date, time, properties.durationMinutes(), free);
    }

    public void delete(Long id) {
        Reservation existing = find(id);
        history.append(ReservationAction.CANCELLED, toResponse(existing));
        reservations.deleteById(id);
    }

    public BookingOutcome bookTable(Long tableId, String idempotencyKey, TableReservationRequest body) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InvalidIdempotencyKeyException("must not be blank");
        }
        synchronized (bookingLock) {
            Optional<IdempotencyRepository.Entry> previous = idempotency.find(idempotencyKey);
            if (previous.isPresent()) {
                IdempotencyRepository.Entry entry = previous.get();
                if (!entry.tableId().equals(tableId) || !entry.body().equals(body)) {
                    throw new UnprocessableRequestException(
                            "Idempotency-Key was already used for a different request");
                }
                return new BookingOutcome(entry.response(), false);
            }

            requireTable(tableId);
            LocalDateTime start = body.date().atTime(body.time());
            LocalDateTime end = start.plusMinutes(properties.durationMinutes());
            if (overlaps(tableId, start, end)) {
                throw new ConflictException("Table " + tableId + " is already booked for that time");
            }

            Reservation saved = reservations.save(new Reservation(null, tableId, body.date(), body.time(),
                    body.partySize(), body.guestName(), body.phone(), end));
            ReservationResponse response = toResponse(saved);
            history.append(ReservationAction.CREATED, response);
            idempotency.put(idempotencyKey, new IdempotencyRepository.Entry(tableId, body, response));
            return new BookingOutcome(response, true);
        }
    }

    private boolean overlaps(Long tableId, LocalDateTime start, LocalDateTime end) {
        return reservations.findByTableId(tableId).stream().anyMatch(r -> {
            LocalDateTime existingStart = r.getDate().atTime(r.getTime());
            LocalDateTime existingEnd = r.getEnd() != null
                    ? r.getEnd()
                    : existingStart.plusMinutes(properties.durationMinutes());
            return existingStart.isBefore(end) && start.isBefore(existingEnd);
        });
    }

    private Reservation find(Long id) {
        return reservations.findById(id).orElseThrow(() -> new NotFoundException("Reservation " + id + " not found"));
    }

    private void requireTable(Long tableId) {
        if (!tables.existsById(tableId)) {
            throw new NotFoundException("Table " + tableId + " not found");
        }
    }

    static ReservationResponse toResponse(Reservation r) {
        return new ReservationResponse(r.getId(), r.getTableId(), r.getDate(), r.getTime(),
                r.getPartySize(), r.getGuestName(), r.getPhone());
    }
}
