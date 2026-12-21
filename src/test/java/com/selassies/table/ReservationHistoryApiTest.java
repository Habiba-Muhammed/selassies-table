package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReservationHistoryApiTest {

    private static final String RESERVATION_BODY = "{\"tableId\":3,\"date\":\"2027-01-05\",\"time\":\"18:00\","
            + "\"partySize\":2,\"guestName\":\"Efua Asante\",\"phone\":\"0271112233\"}";

    @Autowired
    private MockMvc mockMvc;

    private long createExisting() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON).content(RESERVATION_BODY))
                .andExpect(status().isCreated()).andReturn();
        String location = result.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void seededReservationHasCreatedEventFromStartup() throws Exception {
        mockMvc.perform(get("/api/reservations/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].reservationId").value(1))
                .andExpect(jsonPath("$[0].action").value("CREATED"))
                .andExpect(jsonPath("$[0].reservation.guestName").value("Ama Owusu"));
    }

    @Test
    void createUpdateAndCancelAreRecordedInOrderAndSurviveDelete() throws Exception {
        long id = createExisting();

        mockMvc.perform(put("/api/reservations/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\":3,\"date\":\"2027-01-05\",\"time\":\"18:00\","
                                + "\"partySize\":4,\"guestName\":\"Efua Asante\",\"phone\":\"0271112233\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/reservations/" + id)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/reservations/" + id)).andExpect(status().isNotFound());

        mockMvc.perform(get("/api/reservations/" + id + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].action").value("CREATED"))
                .andExpect(jsonPath("$[0].reservation.partySize").value(2))
                .andExpect(jsonPath("$[1].action").value("UPDATED"))
                .andExpect(jsonPath("$[1].reservation.partySize").value(4))
                .andExpect(jsonPath("$[2].action").value("CANCELLED"))
                .andExpect(jsonPath("$[2].reservation.partySize").value(4))
                .andExpect(jsonPath("$[2].reservation.guestName").value("Efua Asante"));
    }

    @Test
    void bookingWritesCreatedEvent() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tables/3/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "history-book-1")
                        .content("{\"date\":\"2027-01-05\",\"time\":\"18:00\",\"partySize\":2,"
                                + "\"guestName\":\"Efua Asante\",\"phone\":\"0271112233\"}"))
                .andExpect(status().isCreated()).andReturn();
        String location = result.getResponse().getHeader("Location");
        String id = location.substring(location.lastIndexOf('/') + 1);

        mockMvc.perform(get("/api/reservations/" + id + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].action").value("CREATED"))
                .andExpect(jsonPath("$[0].reservation.tableId").value(3));
    }

    @Test
    void replayedBookingAddsNoEvent() throws Exception {
        String body = "{\"date\":\"2027-01-06\",\"time\":\"18:00\",\"partySize\":2,"
                + "\"guestName\":\"Efua Asante\",\"phone\":\"0271112233\"}";
        MvcResult first = mockMvc.perform(post("/api/tables/3/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "history-replay-1").content(body))
                .andExpect(status().isCreated()).andReturn();
        String location = first.getResponse().getHeader("Location");
        String id = location.substring(location.lastIndexOf('/') + 1);

        mockMvc.perform(post("/api/tables/3/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "history-replay-1").content(body))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/reservations/" + id + "/history"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void conflictedBookingWritesNoEventForTheExistingReservation() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/tables/3/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "history-conflict-1")
                        .content("{\"date\":\"2027-01-07\",\"time\":\"18:00\",\"partySize\":2,"
                                + "\"guestName\":\"Efua Asante\",\"phone\":\"0271112233\"}"))
                .andExpect(status().isCreated()).andReturn();
        String location = first.getResponse().getHeader("Location");
        String id = location.substring(location.lastIndexOf('/') + 1);

        mockMvc.perform(post("/api/tables/3/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "history-conflict-2")
                        .content("{\"date\":\"2027-01-07\",\"time\":\"18:30\",\"partySize\":2,"
                                + "\"guestName\":\"Other Guest\",\"phone\":\"0270000000\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/reservations/" + id + "/history"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void unknownReservationHasNoHistory() throws Exception {
        mockMvc.perform(get("/api/reservations/999/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
    }
}
