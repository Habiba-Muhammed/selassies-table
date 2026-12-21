# Selassie's Table: Reservations API

Spring Boot API for Selassie's Table's booking app. It manages dining tables and
reservations, with an in-memory store, and is built for the **Spring Web Fundamentals**
applied lab. Read the lab brief alongside this repository.

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs the test suite
```

The API description is at `http://localhost:8080/swagger-ui.html`.

## Endpoints

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/tables` | List the tables |
| GET | `/api/tables/{id}` | Fetch one table |
| POST | `/api/tables` | Add a table |
| PUT | `/api/tables/{id}` | Change a table |
| DELETE | `/api/tables/{id}` | Remove a table |
| GET | `/api/tables/{tableId}/availability?date&time` | Check whether a table is free for a slot (read-only) |
| POST | `/api/tables/{tableId}/reservations` | Book a table; needs an `Idempotency-Key` header |
| GET | `/api/reservations` | List reservations (optional `?date=YYYY-MM-DD`) |
| GET | `/api/reservations/{id}` | Fetch one reservation |
| POST | `/api/reservations` | Make a reservation (no clash check) |
| PUT | `/api/reservations/{id}` | Change a reservation (no clash check) |
| DELETE | `/api/reservations/{id}` | Cancel a reservation |
| GET | `/api/reservations/{id}/history` | List the events for a reservation, oldest first |

Booking uses the table's duration, set by `reservation.duration-minutes` in
`application.properties` (default 90). A booking that overlaps another on the same
table returns 409. Replaying a request with the same `Idempotency-Key` and body returns
the original booking. Reusing a key with a different body returns 422.

Errors use one shape, `ApiError`, with `timestamp`, `status`, `error`, `message` and
`fields`.

## Design and tests

- `DESIGN.md` records the decisions and why they were made.
- `TEST_NOTE.md` lists what the tests cover and what they do not.

## What to hand in

See the lab brief. You will talk through your work in a live review.
