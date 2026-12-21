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
class OpenApiSpecTest {

    private static final String BOOK = "/api/tables/{tableId}/reservations";
    private static final String AVAILABILITY = "/api/tables/{tableId}/availability";
    private static final String HISTORY = "/api/reservations/{id}/history";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void bookingOperationDocumentsAllItsStatusCodes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.responses['404']").exists())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.responses['422']").exists());
    }

    @Test
    void idempotencyKeyIsDocumentedAsRequiredHeader() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.parameters[?(@.name == 'Idempotency-Key')].in")
                        .value(org.hamcrest.Matchers.hasItem("header")))
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.parameters[?(@.name == 'Idempotency-Key')].required")
                        .value(org.hamcrest.Matchers.hasItem(true)));
    }

    @Test
    void bookingTimeFieldShowsAnHhMmExample() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.TableReservationRequest.properties.time.example").value("19:30"));
    }

    @Test
    void bookingRequestBodyHasA19h30Example() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + BOOK + "'].post.requestBody.content['application/json'].examples['Dinner for three'].value.time")
                        .value("19:30"));
    }

    @Test
    void availabilityAndHistoryDocumentTheirStatusCodes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + AVAILABILITY + "'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['" + AVAILABILITY + "'].get.responses['400']").exists())
                .andExpect(jsonPath("$.paths['" + AVAILABILITY + "'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['" + HISTORY + "'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['" + HISTORY + "'].get.responses['404']").exists());
    }

    @Test
    void existingOperationsDocumentTheirRealStatusCodes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/tables'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/tables/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/reservations'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/reservations/{id}'].delete.responses['204']").exists());
    }
}
