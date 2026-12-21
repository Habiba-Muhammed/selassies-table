# Design: reserve-a-table (Selassie's Table)

## 1. Existing contract

These endpoints keep their current status codes, bodies and behaviour.

| Method | URI | Success | Errors today |
| --- | --- | --- | --- |
| GET | `/api/tables`, `/api/tables/{id}` | 200 | 404 unknown table |
| POST | `/api/tables` | 201 + `Location` | 400 invalid |
| PUT / DELETE | `/api/tables/{id}` | 200 / 204 | 404, 400 |
| GET | `/api/reservations`, `/api/reservations/{id}` | 200 | 404 unknown reservation |
| POST | `/api/reservations` | 201 + `Location` | 400 invalid, 404 unknown table |
| PUT / DELETE | `/api/reservations/{id}` | 200 / 204 | 404, 400 |

`POST /api/reservations` has no conflict check and no idempotency. 

## 2. New operation

**Resource:** a reservation made at a table. It is stored in the same reservation store, so `GET /api/reservations` and `GET /api/reservations/{id}` show it.

**URI:** `POST /api/tables/{tableId}/reservations`. The table is in the path because each booking belongs to one table and the URI names the table that must exist. A missing table is therefore a 404 on the URI itself.

**Request headers:** `Idempotency-Key` (required, non-blank, client-generated, e.g. a UUID).

**Request body:**

```json
{"date":"2026-12-24","time":"19:30","partySize":3,"guestName":"Yaa Boateng","phone":"0209988776"}
```

**Response body (201 and 200):** the same `ReservationResponse` shape as the existing endpoints.


| Status | Condition |
| --- | --- |
| 201 Created | First request with this key. Table exists, slot is free, reservation saved. `Location: /api/reservations/{id}`. |
| 200 OK | Key was already used with the same table and same body. Returns the original response. Nothing is created. |
| 400 Bad Request | Missing `Idempotency-Key` header, blank key, or invalid body. Body is `ApiError` with `fields` (`{field: message}`). |
| 404 Not Found | `tableId` in the path is not a known table. |
| 409 Conflict | The table already has a reservation that overlaps the requested slot. The key is **not** stored, so the client can retry later with the same key. |
| 422 Unprocessable Content | The key was already used, but with a different table or a different body. The request is well formed; the key is being misused. |

**Why 404 and not 422 for an unknown table:** the URI names a resource that does not exist, which is the textbook 404. A 422 is for a valid URI whose body contradicts the server's data. Here the table is in the path, so there is no such body field.

**Why 409 and not 422 for a taken slot:** 409 means the request conflicts with the current state of a resource. A taken slot is exactly that, and it is recoverable once the other booking is canceled.

**Why 422 and not 409 for a reused key with a different body:** the conflict here is with the client's own earlier request, not with server state. 422 says "I understood this, but the content is not acceptable for this key".

## 3. Retry safety (Idempotency-Key)

Each key is stored with the table id, the request body (a record, compared with `equals`) and the `ReservationResponse` that was returned.

**First request** (key `K`, table `T`, slot free):
1. No stored entry for `K`.
2. Table `T` exists.
3. No overlapping reservation on `T`.
4. Save the reservation (id `N`). Store `K → (T, body, response N)`.
5. Return 201 with `Location: /api/reservations/N`.

**Second request** (same `K`, same `T`, same body, e.g. after a timeout):
1. Stored entry for `K` found with the same table and body.
2. Return the stored response with 200. No new reservation.

The replay returns the stored response, not a fresh lookup. If the reservation was later canceled, a replay still returns the original response rather than a 404. The replay describes what happened to the first request.

**Concurrency:** steps 1 to 4 run under one lock in the service. Two simultaneous requests with the same key therefore cannot both create a reservation, and two requests for the same slot cannot both pass the overlap check. The lock covers a single JVM only. A real database would need a transaction and a unique constraint.

**Key storage:** in memory, never expires.

## 4. Conflict rule and duration

- Config: `reservation.duration-minutes=90` in `application.properties`, bound through a `@ConfigurationProperties` record. A command-line `--reservation.duration-minutes=...` overrides it.
- On create: `start = date.atTime(time)`, `end = start.plusMinutes(duration)`. Stored with the reservation.
- Overlap: `existing.start < new.end && new.start < existing.end`, checked for reservations on the same table only. Intervals are half-open, so 19:00–20:30 and 20:30–22:00 do not clash.
- Reservations made before this change have no stored end. The service treats them as `start + configured duration`.
- Dates are combined with times, so a booking that runs past midnight is compared correctly.

## 5. Absorbing the planned waitlist without a rewrite

- The waitlist will be a separate resource (for example `POST /api/tables/{tableId}/waitlist`) that reuses the same idempotency mechanism. Nothing here has to change to add it.
- When a reservation is canceled (DELETE), its slot becomes free. A later waitlist service can listen for that and offer the slot. Those new offers are a new resource, so no existing endpoint changes.
- Flexible duration later: an optional `durationMinutes` request field. Adding an optional request field is a safe change under the brief's rules.


## 6. Improvement beyond the brief: availability check

**Endpoint:** `GET /api/tables/{tableId}/availability?date=YYYY-MM-DD&time=HH:mm`

**Response (200):** `{tableId, date, time, durationMinutes, available}`. Nothing is booked.

| Status | Condition |
| --- | --- |
| 200 OK | The table exists. `available` is true when no reservation on that table overlaps the slot. |
| 400 Bad Request | `date` or `time` is missing or not in the expected format. `fields` names the parameter. |
| 404 Not Found | No table with this id. |

**Why it helps the business and the booking app:** today a client learns that a slot is taken only by trying to book it and getting a 409. A check first means the app can show a table as taken without a failed booking attempt. It is also a cheap read for a waitlist to use later.

**Why it can't disagree with booking:** it calls the same `overlaps` method as `bookTable`, so there is one rule for what a clash is. A result of `available: true` can still be overtaken before the client books, which is why the booking endpoint keeps its own check and the operation's description says so.

**Why it's additive:** a new read-only GET with no effect on existing endpoints. Its parameters are read as strings and parsed in the controller, so a bad value gets the standard `ApiError` body. Spring's own parameter conversion would give a different body, which is the problem noted in section 6 for the existing `date` filter.

**Error-shape note:** the new handler for missing query parameters applies only to this endpoint. The existing endpoints have no required parameters, so their behavior is unchanged.

## 7. Reservation history

**Why:** the owner wants any disputed booking to be reconstructable. Today `PUT` overwrites a reservation and `DELETE` removes it, so the earlier state is lost.

**Approach:** every change to a reservation appends an event to a separate history store. The live store and the existing responses are unchanged. `DELETE` still removes the live record and still returns 204 or 404, but it writes a `CANCELLED` event first.

**Events:**

| Action | Written when | Snapshot holds |
| --- | --- | --- |
| `CREATED` | `POST /api/reservations`, or a successful `POST /api/tables/{tableId}/reservations` | The reservation as created |
| `UPDATED` | `PUT /api/reservations/{id}` | The reservation after the change |
| `CANCELLED` | `DELETE /api/reservations/{id}` | The reservation as it was just before removal |

A replayed booking (200), a conflict (409) and a key misuse (422) write nothing. The replay creates no reservation, so there is nothing to record.

**Snapshots:** each event stores the full reservation as a `ReservationResponse`, not the entity. A later edit to the live record cannot change a past event.

**New endpoint:** `GET /api/reservations/{id}/history`

**Response (200):** a list, oldest first. Each item is `{reservationId, action, at, reservation}`, where `at` is the server time as an ISO instant and `reservation` is the snapshot.

| Status | Condition |
| --- | --- |
| 200 OK | At least one event exists for this id. A cancelled reservation still returns 200, and its last event is `CANCELLED`. |
| 404 Not Found | No event has ever been recorded for this id. |

**Why 404 when there is no history:** it means the same as the existing `GET /api/reservations/{id}`. The id has never existed.

**Why `DELETE` still removes the record:** the existing delete behavior (204, 404) stays as it is.

**Seeded reservations:** ids 1 and 2 are seeded directly in the repository, not through the service. The history store seeds a `CREATED` event for each, so the history is complete from startup.

**Storage:** in memory and append-only. The repository exposes only add and read. Nothing in the API can edit or remove an event.

**Limits, to be stated in the test note:**
- History is lost on restart, like the rest of the store.
- No user identity is recorded, because the API has no authentication. An event says what changed, not who changed it.

## 8. Bad path and query values use the standard error body

**Problem:** a value that cannot be converted to its type, such as `GET /api/reservations?date=not-a-date` or `GET /api/tables/abc`, gets Spring's default body `{timestamp, status, error, path}`. That breaks the rule of one error shape.

**Change:** one handler in `GlobalExceptionHandler` for `MethodArgumentTypeMismatchException`. It returns 400 with `ApiError`, and `fields` names the parameter: `{date: "must be YYYY-MM-DD"}` for a date, `{id: "must be a whole number"}` for a number, and `"has an invalid value"` for any other type.

**Effect on existing endpoints:** this changes the body of requests that already fail with 400. The status stays 400. A request that succeeds is unchanged, and so is every 404, 409 and 422. Because the handler is general, a bad id in any path, such as `GET /api/tables/abc`, gets the same fix. That is the same kind of change, and it is listed in the test note.

**Why general and not one endpoint:** one error shape across the API is the rule. A handler just for the `date` parameter would leave the same problem for path ids.

## 9. Structural decisions and why

**Layers.** The controllers handle HTTP only: paths, status codes, headers, and the mapping to and from DTOs. The service holds the rules: the overlap check, the duration, the idempotency decision, and the history writes. The repositories only store and fetch. No service method takes an HTTP type, and no controller method returns an entity.

**Entities never leave the controller boundary.** Responses are `ReservationResponse`, `AvailabilityResponse` and `ReservationEventResponse`. An entity is never serialized directly, so a change to the stored model cannot change the API by accident.
