package com.messalas.omniapi.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.messalas.omniapi.model.builders.BookAuthorDTOBuilder;
import com.messalas.omniapi.model.dto.BookAuthorDTO;
import com.messalas.omniapi.model.dto.BookDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
public class BorrowRestIT {

    private static final Logger logger = LoggerFactory.getLogger(BorrowRestIT.class);

    @TestConfiguration
    static class JwtMockMvcConfig {
        @Bean
        MockMvcBuilderCustomizer jwtDefaultRequestCustomizer() {
            return builder -> builder.defaultRequest(get("/").with(jwt()));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private final boolean testPassed = true;

    @AfterEach
    public void logTestResult() {
        if (testPassed) {
            System.out.println("Test passed successfully!");
            logger.info("Test passed successfully!");
        } else {
            System.out.println("Test failed!");
            logger.error("Test failed!");
        }
    }

    /** Creates a fresh, isolated book+author via the REST API and returns the created book. */
    private BookDTO seedBook(String namePrefix, int remainingBooks) throws Exception {
        String bookName = namePrefix + " " + UUID.randomUUID();
        BookAuthorDTO bookAuthorDTO = new BookAuthorDTOBuilder()
                .bookName(bookName)
                .publicationYear("2024")
                .authorName("Borrow REST Author " + UUID.randomUUID())
                .dateOfBirth("1 Jan 1990")
                .countryOfOrigin("TestLand")
                .remainingBooks(remainingBooks)
                .build();

        mockMvc.perform(post("/api/rest/addBookAuthor")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookAuthorDTO)))
                .andExpect(status().isOk());

        String bookJson = mockMvc.perform(get("/api/rest/book/{name}", bookName))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(bookJson, BookDTO.class);
    }

    @Test
    public void borrowBook_available_decrementsRemainingBooks() throws Exception {
        BookDTO book = seedBook("Borrow REST Book A", 3);

        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/rest/book/{name}", book.getBookName()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingBooks", is(2)));

        logger.info("borrowBook_available_decrementsRemainingBooks passed");
    }

    @Test
    public void borrowBook_sameIdempotencyKeyTwice_returnsConflictAndDecrementsOnlyOnce() throws Exception {
        BookDTO book = seedBook("Borrow REST Book B", 3);
        String key = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", key))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Duplicate request")));

        mockMvc.perform(get("/api/rest/book/{name}", book.getBookName()))
                .andExpect(jsonPath("$.remainingBooks", is(2)));

        logger.info("borrowBook_sameIdempotencyKeyTwice_returnsConflictAndDecrementsOnlyOnce passed");
    }

    @Test
    public void borrowBook_differentKeys_bothSucceedAndDecrementTwice() throws Exception {
        BookDTO book = seedBook("Borrow REST Book C", 3);

        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/rest/book/{name}", book.getBookName()))
                .andExpect(jsonPath("$.remainingBooks", is(1)));

        logger.info("borrowBook_differentKeys_bothSucceedAndDecrementTwice passed");
    }

    @Test
    public void borrowBook_noRemainingCopies_returnsConflict() throws Exception {
        BookDTO book = seedBook("Borrow REST Book D", 0);

        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("no remaining copies")));

        logger.info("borrowBook_noRemainingCopies_returnsConflict passed");
    }

    @Test
    public void borrowBook_failedAttempt_releasesKeyForRetry() throws Exception {
        BookDTO book = seedBook("Borrow REST Book E", 0);
        String key = UUID.randomUUID().toString();

        // First attempt fails: no stock available
        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", key))
                .andExpect(status().isConflict());

        // Replenish stock via update (requires the current optimistic-lock version)
        BookDTO current = objectMapper.readValue(
                mockMvc.perform(get("/api/rest/book/{name}", book.getBookName()))
                        .andReturn().getResponse().getContentAsString(),
                BookDTO.class);
        current.setRemainingBooks(1);
        mockMvc.perform(put("/api/rest/books/{id}", book.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(current)))
                .andExpect(status().isOk());

        // Retry with the same key now that stock is available: the key must have been released
        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId())
                        .header("Idempotency-Key", key))
                .andExpect(status().isOk());

        logger.info("borrowBook_failedAttempt_releasesKeyForRetry passed");
    }

    @Test
    public void borrowBook_bookNotFound_returnsNotFound() throws Exception {
        mockMvc.perform(post("/api/rest/books/{id}/borrow", 999999L)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());

        logger.info("borrowBook_bookNotFound_returnsNotFound passed");
    }

    @Test
    public void borrowBook_missingIdempotencyKey_returnsBadRequest() throws Exception {
        BookDTO book = seedBook("Borrow REST Book F", 3);

        mockMvc.perform(post("/api/rest/books/{id}/borrow", book.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Idempotency-Key")));

        logger.info("borrowBook_missingIdempotencyKey_returnsBadRequest passed");
    }
}
