package com.edu.edumeet.integration.config;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("CORS 사전 요청 테스트")
class CorsTests {

    private static final String BOARD = "/api/v1/class/1/boards/1";

    @Autowired private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {BOARD, BOARD + "/replies/1", "/api/classes/1/categories/1"})
    @DisplayName("허용된 출처의 PUT 사전 요청은 200")
    void allowedOriginPutTest(String path) throws Exception {
        String origin = "http://localhost:3000";

        mockMvc.perform(
                        options(path)
                                .header(HttpHeaders.ORIGIN, origin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andExpect(
                        header().string(
                                        HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS,
                                        containsString("PUT")));
    }

    @Test
    @DisplayName("허용되지 않은 출처의 PUT 사전 요청은 403")
    void disallowedOriginPutTest() throws Exception {
        mockMvc.perform(
                        options(BOARD)
                                .header(HttpHeaders.ORIGIN, "http://not-allowed.test")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
