package com.selassies.table.repository;

import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.dto.TableReservationRequest;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class IdempotencyRepository {

    public record Entry(Long tableId, TableReservationRequest body, ReservationResponse response) {}

    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    public Optional<Entry> find(String key) { return Optional.ofNullable(store.get(key)); }

    public void put(String key, Entry entry) { store.put(key, entry); }
}
