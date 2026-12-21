package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ErrorShapeApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void badDateOnListReturns400WithApiErrorShape() throws Exception {
        mockMvc.perform(get("/api/reservations").param("date", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.fields.date").value("must be YYYY-MM-DD"))
                .andExpect(jsonPath("$.path").doesNotExist());
    }

    @Test
    void nonNumericTableIdReturns400WithApiErrorShape() throws Exception {
        mockMvc.perform(get("/api/tables/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.id").value("must be a whole number"))
                .andExpect(jsonPath("$.path").doesNotExist());
    }

    @Test
    void nonNumericReservationIdOnHistoryReturns400WithApiErrorShape() throws Exception {
        mockMvc.perform(get("/api/reservations/abc/history"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.id").value("must be a whole number"));
    }

    @Test
    void validDateStillFiltersAsBefore() throws Exception {
        mockMvc.perform(get("/api/reservations").param("date", "2026-12-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }
}
