package com.edu.edumeet.integration.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("카카오 로그인 테스트")
class OAuth2LoginTests {

    private static final String EMAIL = "kakao@edumeet.test";
    private static final String CALLBACK = "/login/oauth2/code/kakao";
    private static final String SUCCESS_URL = "http://localhost:3001/oauth2/success";
    private static final String FAILURE_URL = "http://localhost:3001/login?error=oauth_failed";
    private static final String STATE_COOKIE = "oauth2_state";

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static final HttpServer KAKAO = startKakao();

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));

        String kakaoUrl = "http://localhost:" + KAKAO.getAddress().getPort();
        String provider = "spring.security.oauth2.client.provider.kakao.";
        registry.add(provider + "token-uri", () -> kakaoUrl + "/oauth/token");
        registry.add(provider + "user-info-uri", () -> kakaoUrl + "/v2/user/me");
    }

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private RedisTemplate<String, String> redisTemplate;

    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
    }

    @AfterAll
    static void stopKakao() {
        KAKAO.stop(0);
    }

    @Test
    @DisplayName("카카오로 로그인하면 일회용 코드로 토큰을 받고 재발급할 수 있다")
    void loginTest() throws Exception {
        String code = login();

        JsonNode tokens =
                body(
                        exchange(code)
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.email").value(EMAIL)));

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokens.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("tester"));
        postJson(
                        "/api/v1/members/refresh",
                        Map.of("refreshToken", tokens.get("refreshToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("같은 코드를 두 번 쓰면 두 번째는 401이다")
    void codeReuseTest() throws Exception {
        String code = login();
        exchange(code).andExpect(status().isOk());

        assertInvalidCode(exchange(code));
    }

    @Test
    @DisplayName("코드는 60초 뒤에 만료되고 만료된 코드는 401이다")
    void expiredCodeTest() throws Exception {
        String code = login();
        String key = "oauth2:code:" + code;
        assertThat(redisTemplate.getExpire(key)).isBetween(1L, 60L);

        redisTemplate.expire(key, Duration.ZERO);

        assertInvalidCode(exchange(code));
    }

    @Test
    @DisplayName("코드가 비어 있으면 400이다")
    void blankCodeTest() throws Exception {
        exchange(" ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("state 쿠키가 없거나 다르면 로그인에 실패한다")
    void stateMismatchTest() throws Exception {
        String state = state(start());

        MvcResult withoutCookie =
                mockMvc.perform(get(CALLBACK).param("code", "kakao-code").param("state", state))
                        .andReturn();
        MvcResult withOtherCookie =
                mockMvc.perform(
                                get(CALLBACK)
                                        .param("code", "kakao-code")
                                        .param("state", state)
                                        .cookie(new Cookie(STATE_COOKIE, "other")))
                        .andReturn();

        assertFailure(withoutCookie);
        assertFailure(withOtherCookie);
    }

    @Test
    @DisplayName("카카오에서 취소하면 프런트의 실패 주소로 보낸다")
    void cancelTest() throws Exception {
        MvcResult start = start();

        MvcResult result =
                mockMvc.perform(
                                get(CALLBACK)
                                        .param("error", "access_denied")
                                        .param("state", state(start))
                                        .cookie(start.getResponse().getCookie(STATE_COOKIE)))
                        .andReturn();

        assertFailure(result);
    }

    private String login() throws Exception {
        MvcResult start = start();
        Cookie cookie = start.getResponse().getCookie(STATE_COOKIE);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");

        MvcResult result =
                mockMvc.perform(
                                get(CALLBACK)
                                        .param("code", "kakao-code")
                                        .param("state", state(start))
                                        .cookie(cookie))
                        .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
        assertThat(result.getResponse().getCookie(STATE_COOKIE).getMaxAge()).isZero();
        String location = result.getResponse().getRedirectedUrl();
        assertThat(location).startsWith(SUCCESS_URL + "?code=");
        return queryParam(location, "code");
    }

    private MvcResult start() throws Exception {
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/kakao")).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return result;
    }

    private String state(MvcResult start) {
        return queryParam(start.getResponse().getRedirectedUrl(), "state");
    }

    private String queryParam(String url, String name) {
        String value =
                UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private ResultActions exchange(String code) throws Exception {
        return postJson("/api/v1/oauth2/token", Map.of("code", code));
    }

    private ResultActions postJson(String url, Map<String, String> body) throws Exception {
        return mockMvc.perform(
                post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private void assertInvalidCode(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_OAUTH2_CODE"));
    }

    private void assertFailure(MvcResult result) {
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo(FAILURE_URL);
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    private static HttpServer startKakao() {
        try {
            HttpServer server =
                    HttpServer.create(
                            new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            respond(
                    server,
                    "/oauth/token",
                    "{\"token_type\":\"bearer\",\"access_token\":\"kakao-token\",\"expires_in\":3600}");
            respond(
                    server,
                    "/v2/user/me",
                    "{\"id\":1,\"kakao_account\":{\"email\":\""
                            + EMAIL
                            + "\"},\"properties\":{\"nickname\":\"tester\"}}");
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void respond(HttpServer server, String path, String body) {
        server.createContext(
                path,
                exchange -> {
                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
    }
}
