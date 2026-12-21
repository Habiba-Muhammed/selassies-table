package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvailabilityApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static MockHttpServletRequestBuilder check(String date, String time) {
        return get("/api/tables/3/availability").param("date", date).param("time", time);
    }

    private MockHttpServletRequestBuilder book(String time, String key) {
        String body = "{\"date\":\"2026-12-24\",\"time\":\"" + time + "\",\"partySize\":3,"
                + "\"guestName\":\"Yaa Boateng\",\"phone\":\"0209988776\"}";
        return post("/api/tables/3/reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", key)
                .content(body);
    }

    @Test
    void freeSlotIsAvailable() throws Exception {
        mockMvc.perform(check("2026-12-24", "19:30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tableId").value(3))
                .andExpect(jsonPath("$.durationMinutes").value(90))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void bookedSlotIsNotAvailable() throws Exception {
        mockMvc.perform(book("19:30", "avail-key-1")).andExpect(status().isCreated());

        mockMvc.perform(check("2026-12-24", "19:30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
        mockMvc.perform(check("2026-12-24", "20:00"))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void backToBackSlotIsAvailable() throws Exception {
        mockMvc.perform(book("19:30", "avail-key-2")).andExpect(status().isCreated());

        mockMvc.perform(check("2026-12-24", "21:00"))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void checkBooksNothing() throws Exception {
        mockMvc.perform(check("2026-12-24", "19:30")).andExpect(status().isOk());
        mockMvc.perform(check("2026-12-24", "19:30")).andExpect(status().isOk());

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void checkAgreesWithBooking() throws Exception {
        mockMvc.perform(book("19:30", "avail-key-3")).andExpect(status().isCreated());

        mockMvc.perform(check("2026-12-24", "20:00"))
                .andExpect(jsonPath("$.available").value(false));
        mockMvc.perform(book("20:00", "avail-key-4"))
                .andExpect(status().isConflict());
    }

    @Test
    void unknownTableReturns404() throws Exception {
        mockMvc.perform(get("/api/tables/99/availability").param("date", "2026-12-24").param("time", "19:30"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void missingDateReturns400WithFieldDetail() throws Exception {
        mockMvc.perform(get("/api/tables/3/availability").param("time", "19:30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void badTimeReturns400WithFieldDetail() throws Exception {
        mockMvc.perform(check("2026-12-24", "7pm"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").exists());
    }
}
