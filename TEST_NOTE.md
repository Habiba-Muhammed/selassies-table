# Test note: reserve-a-table

## What is covered

Run with `mvn test`: 48 tests, all passing. The spec tests also check the `19:30` example on the booking body's `time` field and on the request-body example that Swagger UI uses. `OpenApiSpecTest` (6) reads the generated `/v3/api-docs` through MockMvc and checks that the documented status codes exist for each operation, including the required `Idempotency-Key` header. It runs without a server. 13 are the original tests (`ReservationApiTest`, `TableApiTest`), unchanged. 11 cover the booking endpoint (`TableReservationApiTest`), 8 cover the availability check (`AvailabilityApiTest`), 6 cover the history (`ReservationHistoryApiTest`) and 4 cover the error shape for bad values (`ErrorShapeApiTest`).

Error shape tests:

| Test | Status | What it proves |
| --- | --- | --- |
| `badDateOnListReturns400WithApiErrorShape` | 400 | `date=not-a-date` returns `ApiError` with `fields.date`, and no Spring `path` key. |
| `nonNumericTableIdReturns400WithApiErrorShape` | 400 | `/api/tables/abc` returns `ApiError` with `fields.id`. |
| `nonNumericReservationIdOnHistoryReturns400WithApiErrorShape` | 400 | The same for the new history endpoint. |
| `validDateStillFiltersAsBefore` | 200 | A good date still filters the list. | Every test asserts the status code, so a change to any status fails the test.

History tests:

| Test | Status | What it proves |
| --- | --- | --- |
| `seededReservationHasCreatedEventFromStartup` | 200 | Seeded reservation 1 has a `CREATED` event from startup, with its data. |
| `createUpdateAndCancelAreRecordedInOrderAndSurviveDelete` | 204, 404, 200 | `POST`, `PUT` and `DELETE` leave `CREATED`, `UPDATED`, `CANCELLED` in order. After delete the live record is gone (404) but the history still shows the cancelled state. |
| `bookingWritesCreatedEvent` | 201, then 200 | A booking through the new endpoint writes a `CREATED` event. |
| `replayedBookingAddsNoEvent` | 201, then 200 | A replayed booking writes no second event. |
| `conflictedBookingWritesNoEventForTheExistingReservation` | 409 | A refused booking leaves the existing reservation's history unchanged. |
| `unknownReservationHasNoHistory` | 404 | An id that never existed is a 404 with the standard body. |

Availability tests:

| Test | Status | What it proves |
| --- | --- | --- |
| `freeSlotIsAvailable` | 200 | An empty table reports the slot as available, with the 90-minute duration. |
| `bookedSlotIsNotAvailable` | 200 | After a booking, the same slot and an overlapping one (20:00) are unavailable. |
| `backToBackSlotIsAvailable` | 200 | 21:00 is available after a 19:30 booking, as with the booking endpoint. |
| `checkBooksNothing` | 200 | Two checks leave no reservation behind. |
| `checkAgreesWithBooking` | 200, then 409 | The check says a slot is taken, and booking it is refused. |
| `unknownTableReturns404` | 404 | Unknown table is a 404 with the standard body. |
| `missingDateReturns400WithFieldDetail` | 400 | Missing `date` is named in `fields`. |
| `badTimeReturns400WithFieldDetail` | 400 | A malformed `time` is named in `fields`. |

| Test | Status | What it proves |
| --- | --- | --- |
| `createsAReservationWith201AndLocation` | 201 | First booking creates a reservation, with `Location` pointing at it. |
| `sameKeyAndBodyReturns200AndCreatesNoDuplicate` | 201, then 200 | Retry with the same key returns the original reservation (id 3). Only one reservation exists afterwards. This is the retry-safety test. |
| `overlappingSlotReturns409WithApiErrorShape` | 409 | A clashing slot on the same table is refused, with the standard error body. |
| `backToBackSlotIsAllowedBecauseIntervalsAreHalfOpen` | 201 | 19:30 plus 90 minutes ends at 21:00, so a 21:00 booking is allowed. |
| `conflictDoesNotStoreTheKey` | 409, then 201 | After a conflict, the same key can be used for a free slot. The key is not burned. |
| `reusedKeyWithDifferentBodyReturns422` | 422 | Same key, different body is refused. |
| `reusedKeyForAnotherTableReturns422` | 422 | Same key, different table is refused. |
| `unknownTableReturns404` | 404 | An unknown table in the path is a 404. |
| `missingIdempotencyKeyReturns400WithFieldDetail` | 400 | Missing header is a 400 in the standard error body, with `fields['Idempotency-Key']`. |
| `blankIdempotencyKeyReturns400WithFieldDetail` | 400 | A whitespace-only key is a 400 in the same shape. |
| `invalidBodyReturns400WithFieldDetail` | 400 | Invalid body lists each bad field. |

The existing endpoints are covered by their original tests, which check that their status codes and responses have not changed.

## What is NOT covered

- **Concurrent requests.** No test sends two requests at the same moment. The lock in `ReservationService.bookTable` is reasoned about, not tested under real parallelism.
- **Availability going stale.** A `true` from the availability check can be overtaken before the client books. The tests don't cover that race; the booking endpoint's own check is what protects against it.
- **Restart.** The reservations and the idempotency keys live in memory. A restart loses both, so a retry after a restart can create a duplicate. Nothing tests this, and it is a real limitation.
- **Key expiry.** Keys are never removed, so memory grows with every booking.
- **Duration override.** The 90-minute value is exercised by the back-to-back test. Overriding it, for example with `--reservation.duration-minutes=`, is not tested.
- **Existing endpoints and conflicts.** `POST /api/reservations` and `PUT /api/reservations/{id}` still have no conflict check. The original tests only confirm their behaviour is unchanged; nothing asserts or fixes the double-booking they allow.
- **`endTime` in responses.** It is stored but not returned. A `PUT` on the old endpoint discards the stored end and falls back to the configured duration. Neither is tested.
- **History, limits.** History is in memory, so a restart loses it, like the rest of the store. It records what changed, not who changed it, because the API has no authentication. Timestamps come from the server clock; the tests check order, not times. The old `POST` and `PUT` endpoints also write events, but their responses are unchanged.
- **OpenAPI.** `OpenApiSpecTest` checks the status codes and the required header in the generated spec, but not the schemas. The app itself has not been started on this machine: Tomcat fails with a loopback socket error that plain Java also hits, so the served spec and Swagger UI have not been checked by eye in a browser.

## Fixed: bad values had Spring's default error body

`GET /api/reservations?date=not-a-date` returned 400 with Spring's default body `{timestamp, status, error, path}` instead of the project's `ApiError` shape. One handler now covers every value that cannot be converted to its type (DESIGN.md section 9). The status is still 400; only the body changed.

Effects beyond the date:
- Any bad path or query value now gets `ApiError`, including `GET /api/tables/abc` and `GET /api/reservations/abc`. Those requests failed with 400 before, so their status is unchanged.
- Requests that succeed, and every 404, 409 and 422, are unchanged.

Not covered: a value that fails on a type I have not listed gets the generic message "has an invalid value". No test checks that message.
