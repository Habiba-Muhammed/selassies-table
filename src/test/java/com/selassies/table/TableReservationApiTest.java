package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TableReservationApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String KEY = "6f1c2e3a-0000-4000-8000-000000000001";
    private static final String OTHER_KEY = "6f1c2e3a-0000-4000-8000-000000000002";

    private static final String BODY = """
            {"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    private static MockHttpServletRequestBuilder book(long tableId, String key, String body) {
        MockHttpServletRequestBuilder request = post("/api/tables/{id}/reservations", tableId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        return key == null ? request : request.header("Idempotency-Key", key);
    }

    @Test
    void createsAReservationWith201AndLocation() throws Exception {
        mockMvc.perform(book(3, KEY, BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/reservations/3")))
                .andExpect(jsonPath("$.tableId").value(3))
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"));
    }

    @Test
    void sameKeyAndBodyReturns200AndCreatesNoDuplicate() throws Exception {
        mockMvc.perform(book(3, KEY, BODY)).andExpect(status().isCreated());

        mockMvc.perform(book(3, KEY, BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void overlappingSlotReturns409WithApiErrorShape() throws Exception {
        mockMvc.perform(book(3, KEY, BODY)).andExpect(status().isCreated());

        mockMvc.perform(book(3, OTHER_KEY, BODY.replace("19:30", "20:00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void backToBackSlotIsAllowedBecauseIntervalsAreHalfOpen() throws Exception {
        mockMvc.perform(book(3, KEY, BODY)).andExpect(status().isCreated());

        mockMvc.perform(book(3, OTHER_KEY, BODY.replace("19:30", "21:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void conflictDoesNotStoreTheKey() throws Exception {
        mockMvc.perform(book(3, KEY, BODY)).andExpect(status().isCreated());

        mockMvc.perform(book(3, OTHER_KEY, BODY.replace("19:30", "20:00")))
                .andExpect(status().isConflict());

        mockMvc.perform(book(3, OTHER_KEY, BODY.replace("19:30", "22:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void reusedKeyWithDifferentBodyReturns422() throws Exception {
        mockMvc.perform(book(3, KEY, BODY)).andExpect(status().isCreated());

        mockMvc.perform(book(3, KEY, BODY.replace("\"partySize\":3", "\"partySize\":4")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void reusedKeyForAnotherTableReturns422() throws Exception {
        mockMvc.perform(book(3, KEY, BODY)).andExpect(status().isCreated());

        mockMvc.perform(book(4, KEY, BODY)).andExpect(status().isUnprocessableContent());
    }

    @Test
    void unknownTableReturns404() throws Exception {
        mockMvc.perform(book(99, KEY, BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void missingIdempotencyKeyReturns400WithFieldDetail() throws Exception {
        mockMvc.perform(book(3, null, BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void blankIdempotencyKeyReturns400WithFieldDetail() throws Exception {
        mockMvc.perform(book(3, "   ", BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void invalidBodyReturns400WithFieldDetail() throws Exception {
        mockMvc.perform(book(3, KEY, "{\"partySize\":0,\"guestName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists())
                .andExpect(jsonPath("$.fields.partySize").exists())
                .andExpect(jsonPath("$.fields.guestName").exists());
    }
}
