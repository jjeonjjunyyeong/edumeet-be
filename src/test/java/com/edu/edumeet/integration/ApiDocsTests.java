package com.edu.edumeet.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiDocsTests {

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("토큰 없이 /api-docs를 받을 수 있다")
    void apiDocsWithoutToken() throws Exception {
        mockMvc.perform(get("/api-docs")).andExpect(status().isOk());
    }
}
