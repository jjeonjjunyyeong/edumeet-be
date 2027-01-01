package com.edu.edumeet.integration.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.exception.ErrorPageController;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("엔드포인트 접근 테스트")
class EndpointAccessTests {

    private static final List<String> OPEN =
            List.of(
                    "POST /api/v1/members/signup",
                    "POST /api/v1/members/login",
                    "POST /api/v1/members/refresh",
                    "POST /api/v1/members/send-code",
                    "POST /api/v1/members/verification",
                    "GET /api/v1/members/email-check",
                    "POST /api/v1/oauth2/token");

    private static final List<String> AUTHENTICATED =
            List.of(
                    "GET /api/v1/members/me",
                    "POST /api/v1/members/logout",
                    "GET /api/v1/members/search",
                    "POST /api/v1/classroom",
                    "GET /api/v1/classroom",
                    "GET /api/v1/classroom/joined",
                    "GET /api/v1/classroom/invite",
                    "PATCH /api/v1/classroom/status",
                    "GET /api/v1/classroom/{classId}",
                    "DELETE /api/v1/classroom/{classId}",
                    "POST /api/v1/classroom/{classId}/invite",
                    "GET /api/v1/classroom/{classId}/members",
                    "DELETE /api/v1/classroom/{classId}/members/{memberId}",
                    "POST /api/v1/classroom/thumbnail",
                    "DELETE /api/v1/classroom/thumbnail/{uuid}",
                    "GET /api/v1/classroom/thumbnail/debug/storage",
                    "GET /api/v1/classroom/thumbnail/debug/{uuid}",
                    "POST /api/v1/upload",
                    "POST /api/v1/upload/presigned-url",
                    "GET /api/v1/upload/{fileName}",
                    "DELETE /api/v1/upload/{fileName}",
                    "GET /api/v1/upload/list/{domain}/{referenceId}",
                    "GET /api/classes/{classId}/categories",
                    "GET /api/classes/{classId}/categories/roots",
                    "GET /api/classes/{classId}/categories/{parentId}/subcategories",
                    "GET /api/classes/{classId}/categories/{id}",
                    "POST /api/classes/{classId}/categories",
                    "PUT /api/classes/{classId}/categories/{id}",
                    "DELETE /api/classes/{classId}/categories/{id}",
                    "PATCH /api/classes/{classId}/categories/{id}/move",
                    "PATCH /api/classes/{classId}/categories/{id}/active",
                    "PATCH /api/classes/{classId}/categories/{id}/threshold",
                    "GET /api/v1/class/{classId}/boards",
                    "GET /api/v1/class/{classId}/boards/{id}",
                    "POST /api/v1/class/{classId}/boards",
                    "PUT /api/v1/class/{classId}/boards/{id}",
                    "DELETE /api/v1/class/{classId}/boards/{id}",
                    "PATCH /api/v1/class/{classId}/boards/{id}/restore",
                    "POST /api/v1/class/{classId}/boards/{id}/favorite",
                    "POST /api/v1/class/{classId}/boards/{id}/dislike",
                    "GET /api/v1/class/{classId}/boards/{boardId}/replies",
                    "GET /api/v1/class/{classId}/boards/{boardId}/replies/hierarchical",
                    "GET /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}",
                    "GET /api/v1/class/{classId}/boards/{boardId}/replies/{parentId}/children",
                    "POST /api/v1/class/{classId}/boards/{boardId}/replies",
                    "POST /api/v1/class/{classId}/boards/{boardId}/replies/{parentId}/reply",
                    "PUT /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}",
                    "DELETE /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}",
                    "GET /api/v1/class/{classId}/assignments",
                    "GET /api/v1/class/{classId}/assignments/{id}",
                    "POST /api/v1/class/{classId}/assignments",
                    "DELETE /api/v1/class/{classId}/assignments/{id}",
                    "PATCH /api/v1/class/{classId}/assignments/{id}/restore",
                    "POST /api/v1/class/{classId}/submissions/assignment/{assignmentId}",
                    "GET /api/v1/class/{classId}/submissions/me/assignments/{assignmentId}",
                    "GET /api/v1/class/{classId}/submissions/me/assignments",
                    "GET /api/v1/class/{classId}/submissions/students/{memberId}/assignments/{assignmentId}",
                    "GET /api/v1/class/{classId}/submissions/students/{memberId}/assignments",
                    "POST /api/v1/meetingroom/token",
                    "PATCH /api/v1/meetingroom/{meetingId}",
                    "GET /api/v1/meetingroom/{classId}",
                    "GET /api/v1/meetingroom/room/{roomName}",
                    "GET /api/v1/meeting/files/download/{meetingId}",
                    "GET /api/v1/meeting/files/info/{meetingId}",
                    "GET /api/v1/meeting/files/exists/{meetingId}",
                    "GET /api/v1/meeting/summary/{classId}",
                    "POST /api/v1/meeting/summary/{classId}");

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
    }

    @Test
    @DisplayName("실제 매핑과 표가 같다")
    void mappingTest() {
        List<String> mappings =
                handlerMapping.getHandlerMethods().entrySet().stream()
                        .filter(entry -> isApplicationController(entry.getValue().getBeanType()))
                        .flatMap(
                                entry ->
                                        entry.getKey().getMethodsCondition().getMethods().stream()
                                                .flatMap(
                                                        method ->
                                                                entry
                                                                        .getKey()
                                                                        .getPatternValues()
                                                                        .stream()
                                                                        .map(
                                                                                path ->
                                                                                        method + " "
                                                                                                + path)))
                        .toList();

        assertThat(mappings)
                .containsExactlyInAnyOrderElementsOf(
                        Stream.concat(OPEN.stream(), AUTHENTICATED.stream()).toList());
    }

    @ParameterizedTest
    @FieldSource("AUTHENTICATED")
    @DisplayName("익명은 401")
    void anonymousTest(String endpoint) throws Exception {
        anonymous(endpoint)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @FieldSource("OPEN")
    @DisplayName("열린 엔드포인트는 익명 요청이 컨트롤러까지 가서 본문이 없어 400")
    void openTest(String endpoint) throws Exception {
        anonymous(endpoint).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/actuator/health",
                "/actuator/metrics",
                "/actuator/metrics/jvm.memory.used"
            })
    @DisplayName("Actuator는 익명이면 401이고 로그인하면 인증을 통과한다")
    void actuatorTest(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());

        String token = TestTokens.bearer(memberRepository, jwtService, "actuator@edumeet.test");
        int loginStatus =
                mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        assertThat(loginStatus).isNotIn(401, 403, 404);
    }

    private boolean isApplicationController(Class<?> type) {
        return type.getName().startsWith("com.edu.edumeet") && type != ErrorPageController.class;
    }

    private ResultActions anonymous(String endpoint) throws Exception {
        String[] parts = endpoint.split(" ");
        return mockMvc.perform(
                request(HttpMethod.valueOf(parts[0]), parts[1].replaceAll("\\{\\w+}", "1")));
    }
}
