package com.edu.edumeet.integration.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.domain.RefreshToken;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.member.repository.RefreshTokenRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("회원 로그인·토큰 재발급·로그아웃 테스트")
class MemberTokenTests {

    private static final String EMAIL = "member@edumeet.test";
    private static final String PASSWORD = "password1234";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private JwtService jwtService;

    @Autowired private ObjectMapper objectMapper;

    @Value("${jwt.secret}")
    private String secret;

    private MockMvc mockMvc;

    private Long memberId;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        memberId =
                memberRepository
                        .save(Member.create(EMAIL, PASSWORD, "tester", passwordEncoder))
                        .getId();
    }

    @Test
    @DisplayName("로그인하면 access·refresh 토큰을 주고 refresh 토큰을 저장한다")
    void loginTest() throws Exception {
        JsonNode tokens = login();

        String accessToken = tokens.get("accessToken").asText();
        String refreshToken = tokens.get("refreshToken").asText();
        assertThat(tokens.get("email").asText()).isEqualTo(EMAIL);
        assertThat(jwtService.extractUsername(accessToken)).isEqualTo(EMAIL);
        assertThat(jwtService.getMemberIdFromToken(accessToken)).isEqualTo(memberId);
        assertThat(refreshTokenRepository.findByMemberId(memberId))
                .get()
                .extracting(RefreshToken::getTokenHash)
                .isEqualTo(RefreshToken.hash(refreshToken));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401이고 refresh 토큰을 저장하지 않는다")
    void loginWithWrongPasswordTest() throws Exception {
        mockMvc.perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        json(Map.of("email", EMAIL, "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));

        assertThat(refreshTokenRepository.findByMemberId(memberId)).isEmpty();
    }

    @Test
    @DisplayName("저장된 refresh 토큰으로 재발급하면 새 access 토큰을 준다")
    void refreshTest() throws Exception {
        String refreshToken = login().get("refreshToken").asText();

        String body =
                mockMvc.perform(
                                post("/api/v1/members/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json(Map.of("refreshToken", refreshToken))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.email").value(EMAIL))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String newAccessToken = objectMapper.readTree(body).get("accessToken").asText();
        assertThat(jwtService.isTokenValid(newAccessToken)).isTrue();
        assertThat(jwtService.getMemberIdFromToken(newAccessToken)).isEqualTo(memberId);
    }

    @Test
    @DisplayName("로그아웃하면 저장된 refresh 토큰을 지운다")
    void logoutTest() throws Exception {
        String accessToken = login().get("accessToken").asText();

        mockMvc.perform(
                        post("/api/v1/members/logout")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());

        assertThat(refreshTokenRepository.findByMemberId(memberId)).isEmpty();
    }

    @Test
    @DisplayName("로그아웃한 뒤 refresh 토큰으로 재발급하면 401이다")
    void refreshAfterLogoutTest() throws Exception {
        JsonNode tokens = login();
        mockMvc.perform(
                        post("/api/v1/members/logout")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokens.get("accessToken").asText()))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post("/api/v1/members/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        json(
                                                Map.of(
                                                        "refreshToken",
                                                        tokens.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        assertThat(refreshTokenRepository.findByMemberId(memberId)).isEmpty();
    }

    @Test
    @DisplayName("깨진 refresh 토큰으로 재발급하면 401이다")
    void refreshWithMalformedTokenTest() throws Exception {
        mockMvc.perform(
                        post("/api/v1/members/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("refreshToken", "broken"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    @DisplayName("refresh 토큰을 Authorization 헤더에 넣으면 401이다")
    void refreshTokenAsAccessTokenTest() throws Exception {
        String refreshToken = login().get("refreshToken").asText();

        mockMvc.perform(
                        get("/api/classes/{classId}/categories", 1L)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("refresh 토큰으로 내 정보를 조회하면 401이다")
    void refreshTokenOnMeTest() throws Exception {
        String refreshToken = login().get("refreshToken").asText();

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("access 토큰으로 재발급하면 401이고 저장된 refresh 토큰은 그대로다")
    void refreshWithAccessTokenTest() throws Exception {
        JsonNode tokens = login();

        mockMvc.perform(
                        post("/api/v1/members/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        json(
                                                Map.of(
                                                        "refreshToken",
                                                        tokens.get("accessToken").asText()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        assertThat(refreshTokenRepository.findByMemberId(memberId))
                .get()
                .extracting(RefreshToken::getTokenHash)
                .isEqualTo(RefreshToken.hash(tokens.get("refreshToken").asText()));
    }

    @Test
    @DisplayName("종류가 없는 토큰으로 API를 부르면 401이다")
    void untypedTokenAsAccessTokenTest() throws Exception {
        mockMvc.perform(
                        get("/api/classes/{classId}/categories", 1L)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + untypedToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("종류가 없는 토큰은 저장돼 있어도 재발급하면 401이다")
    void refreshWithUntypedTokenTest() throws Exception {
        String token = untypedToken();
        refreshTokenRepository.save(
                RefreshToken.create(memberId, token, "family", LocalDateTime.now().plusHours(1)));

        mockMvc.perform(
                        post("/api/v1/members/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("refreshToken", token))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    @DisplayName("인증을 요구하는 경로는 토큰 없이 401, access 토큰으로 200이다")
    void accessTokenAuthenticatesTest() throws Exception {
        String accessToken = login().get("accessToken").asText();

        mockMvc.perform(get("/api/classes/{classId}/categories", 1L))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/classes/{classId}/categories", 1L)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());
    }

    private String untypedToken() {
        return Jwts.builder()
                .claim("memberId", memberId)
                .setSubject(EMAIL)
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)))
                .compact();
    }

    private JsonNode login() throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/members/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                json(Map.of("email", EMAIL, "password", PASSWORD))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return objectMapper.readTree(body);
    }

    private String json(Map<String, String> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
