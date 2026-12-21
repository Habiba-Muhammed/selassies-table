package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ConcurrentBookingApiTest {

    private static final int PARALLEL_REQUESTS = 10;
    private static final String BODY = """
            {"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void parallelRequestsForOneSlotWithDifferentKeysBookOnlyOne() throws Exception {
        List<Integer> statuses = runSimultaneously(i -> book("parallel-key-" + i, BODY));

        assertEquals(1, Collections.frequency(statuses, 201), "exactly one booking should be created: " + statuses);
        assertEquals(PARALLEL_REQUESTS - 1, Collections.frequency(statuses, 409), "the rest should clash: " + statuses);
        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void parallelRetriesWithOneKeyCreateOneBookingAndReplayTheRest() throws Exception {
        List<Integer> statuses = runSimultaneously(i -> book("shared-key", BODY));

        assertEquals(1, Collections.frequency(statuses, 201), "exactly one request should create: " + statuses);
        assertEquals(PARALLEL_REQUESTS - 1, Collections.frequency(statuses, 200), "the rest should replay: " + statuses);
        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    private MockHttpServletRequestBuilder book(String key, String body) {
        return post("/api/tables/{id}/reservations", 3)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", key)
                .content(body);
    }

    private List<Integer> runSimultaneously(IntFunction<MockHttpServletRequestBuilder> request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_REQUESTS);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < PARALLEL_REQUESTS; i++) {
                MockHttpServletRequestBuilder builder = request.apply(i);
                Callable<Integer> call = () -> {
                    go.await();
                    return mockMvc.perform(builder).andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(call));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }
}
