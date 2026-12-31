package com.edu.edumeet.integration.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.service.MemberService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("오류 응답 형식 테스트")
class ErrorResponseTests {

    private static final String EMAIL = "member@edumeet.test";
    private static final String CATEGORIES = "/api/classes/1/categories";
    private static final String REPLIES = "/api/v1/class/1/boards/1/replies";
    private static final String LOGIN = "/api/v1/members/login";
    private static final String INTERNAL_MESSAGE = "internal-message";

    @Autowired private TestRestTemplate restTemplate;

    @Autowired private JwtService jwtService;

    @Autowired private ObjectMapper objectMapper;

    @Value("${jwt.secret}")
    private String secret;

    @MockitoBean private MemberService memberService;

    @MockitoSpyBean private UserDetailsService userDetailsService;

    private String token;

    @BeforeEach
    void setUp() {
        willReturn(User.withUsername(EMAIL).password("password").authorities("ROLE_USER").build())
                .given(userDetailsService)
                .loadUserByUsername(EMAIL);
        token = jwtService.generateAccessToken(1L, EMAIL);
    }

    @Test
    @DisplayName("토큰이 없으면 401 UNAUTHORIZED")
    void missingTokenTest() throws Exception {
        JsonNode body =
                assertProblem(
                        send(HttpMethod.GET, CATEGORIES, null, null),
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED",
                        "인증이 필요합니다.");

        assertThat(body.get("instance").asText()).isEqualTo(CATEGORIES);
    }

    @Test
    @DisplayName("형식이 깨진 토큰은 401 INVALID_TOKEN")
    void malformedTokenTest() throws Exception {
        assertInvalidToken("broken");
    }

    @Test
    @DisplayName("만료된 토큰은 401 INVALID_TOKEN")
    void expiredTokenTest() throws Exception {
        assertInvalidToken(
                Jwts.builder()
                        .claim("typ", "access")
                        .setSubject(EMAIL)
                        .setExpiration(new Date(System.currentTimeMillis() - 1000))
                        .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)))
                        .compact());
    }

    @Test
    @DisplayName("회원이 없는 토큰은 401 INVALID_TOKEN")
    void unknownMemberTokenTest() throws Exception {
        assertInvalidToken(jwtService.generateAccessToken(1L, "unknown@edumeet.test"));
    }

    @Test
    @DisplayName("검증에 실패하면 400 INVALID_INPUT과 필드별 메시지")
    void validationTest() throws Exception {
        JsonNode body =
                assertProblem(
                        send(HttpMethod.POST, REPLIES, token, "{\"boardId\":1,\"replayer\":\"a\"}"),
                        HttpStatus.BAD_REQUEST,
                        "INVALID_INPUT",
                        "입력값이 올바르지 않습니다.");

        assertThat(body.get("errors")).hasSize(1);
        assertThat(body.at("/errors/0/field").asText()).isEqualTo("replyText");
        assertThat(body.at("/errors/0/message").asText()).isEqualTo("비어있으면 안된다.");
    }

    @Test
    @DisplayName("JSON이 깨졌거나 경로 변수의 타입이 다르면 400 BAD_REQUEST")
    void unreadableRequestTest() throws Exception {
        assertProblem(
                send(HttpMethod.POST, REPLIES, token, "{"),
                HttpStatus.BAD_REQUEST,
                "BAD_REQUEST",
                "잘못된 요청입니다.");
        assertProblem(
                send(HttpMethod.GET, "/api/classes/abc/categories", token, null),
                HttpStatus.BAD_REQUEST,
                "BAD_REQUEST",
                "잘못된 요청입니다.");
    }

    @Test
    @DisplayName("권한이 없으면 403 FORBIDDEN")
    void accessDeniedTest() throws Exception {
        willThrow(new AccessDeniedException(INTERNAL_MESSAGE)).given(memberService).login(any());

        assertProblem(
                send(HttpMethod.POST, LOGIN, null, "{}"),
                HttpStatus.FORBIDDEN,
                "FORBIDDEN",
                "권한이 없습니다.");
    }

    @Test
    @DisplayName("없는 경로는 404, 지원하지 않는 메서드는 405, 지원하지 않는 본문은 415")
    void unsupportedRequestTest() throws Exception {
        assertProblem(
                send(HttpMethod.GET, "/unknown", token, null),
                HttpStatus.NOT_FOUND,
                "NOT_FOUND",
                "요청한 대상을 찾을 수 없습니다.");
        assertProblem(
                send(HttpMethod.DELETE, LOGIN, null, null),
                HttpStatus.METHOD_NOT_ALLOWED,
                "METHOD_NOT_ALLOWED",
                "지원하지 않는 HTTP 메서드입니다.");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_PLAIN);
        assertProblem(
                restTemplate.exchange(
                        LOGIN, HttpMethod.POST, new HttpEntity<>("text", headers), String.class),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "UNSUPPORTED_MEDIA_TYPE",
                "지원하지 않는 Content-Type입니다.");
    }

    @Test
    @DisplayName("컨트롤러에서 잡지 못한 예외는 토큰이 있어도 없어도 500이고 예외 메시지를 내보내지 않는다")
    void unexpectedExceptionTest() throws Exception {
        willThrow(new IllegalStateException(INTERNAL_MESSAGE)).given(memberService).login(any());

        assertInternalServerError(send(HttpMethod.POST, LOGIN, null, "{}"));
        assertInternalServerError(send(HttpMethod.POST, LOGIN, token, "{}"));
    }

    @Test
    @DisplayName("필터에서 난 예외도 오류 페이지를 거쳐 같은 형식의 500으로 나간다")
    void filterExceptionTest() throws Exception {
        willThrow(new IllegalStateException(INTERNAL_MESSAGE))
                .given(userDetailsService)
                .loadUserByUsername(EMAIL);

        JsonNode body = assertInternalServerError(send(HttpMethod.GET, CATEGORIES, token, null));

        assertThat(body.get("instance").asText()).isEqualTo(CATEGORIES);
    }

    private ResponseEntity<String> send(HttpMethod method, String path, String token, String json) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (json != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return restTemplate.exchange(path, method, new HttpEntity<>(json, headers), String.class);
    }

    private void assertInvalidToken(String invalidToken) throws Exception {
        assertProblem(
                send(HttpMethod.GET, CATEGORIES, invalidToken, null),
                HttpStatus.UNAUTHORIZED,
                "INVALID_TOKEN",
                "유효하지 않은 토큰입니다.");
    }

    private JsonNode assertInternalServerError(ResponseEntity<String> response) throws Exception {
        return assertProblem(
                response,
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_SERVER_ERROR",
                "서버 오류가 발생했습니다.");
    }

    private JsonNode assertProblem(
            ResponseEntity<String> response, HttpStatus status, String code, String detail)
            throws Exception {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).doesNotContain(INTERNAL_MESSAGE, "timestamp", "Exception");
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.get("status").asInt()).isEqualTo(status.value());
        assertThat(body.get("code").asText()).isEqualTo(code);
        assertThat(body.get("detail").asText()).isEqualTo(detail);
        return body;
    }
}
