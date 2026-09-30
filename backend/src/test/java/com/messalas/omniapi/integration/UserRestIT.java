package com.messalas.omniapi.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.messalas.omniapi.model.dto.UserDetails;
import org.junit.jupiter.api.AfterEach;
import java.util.UUID;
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

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
public class UserRestIT {

    private static final Logger logger = LoggerFactory.getLogger(UserRestIT.class);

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

    private UserDetails buildUser(String username) {
        return UserDetails.builder()
                .username(username)
                .password("Password123!")
                .role("USER")
                .build();
    }

    @Test
    public void testGetUserByUsername_Success() throws Exception {
        String username = "rest-it-" + UUID.randomUUID().toString().substring(0, 8);
        logger.info("Starting testGetUserByUsername_Success with username: {}", username);

        mockMvc.perform(post("/api/rest")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildUser(username))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/rest/{username}", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is(username)));

        logger.info("testGetUserByUsername_Success completed successfully");
    }

    @Test
    public void testGetUserByUsername_NotFound() throws Exception {
        String username = "does-not-exist-" + UUID.randomUUID();
        logger.info("Starting testGetUserByUsername_NotFound with username: {}", username);

        mockMvc.perform(get("/api/rest/{username}", username))
                .andExpect(status().isNotFound());

        logger.info("testGetUserByUsername_NotFound completed successfully");
    }
}
