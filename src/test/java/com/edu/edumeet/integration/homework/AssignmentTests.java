package com.edu.edumeet.integration.homework;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("과제 API 테스트")
class AssignmentTests {

    private static final String OWNER_EMAIL = "owner@edumeet.test";
    private static final Long UNKNOWN_ID = 999_999L;

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private EntityManager entityManager;

    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private String ownerToken;
    private Long classId;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        Long ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        send(
                post("/api/v1/classroom"),
                Map.of(
                        "title",
                        "자바 기초",
                        "description",
                        "입문 강의",
                        "limit",
                        30,
                        "tags",
                        List.of("자바")));
        classId = classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).get(0).getId();
    }

    @Test
    @DisplayName("없는 과제의 상세를 조회하면 404로 거절한다")
    void detailUnknownAssignmentTest() throws Exception {
        expectNotFound(send(get(assignmentUrl(UNKNOWN_ID))));
    }

    @Test
    @DisplayName("삭제된 과제의 상세를 조회하면 404로 거절한다")
    void detailDeletedAssignmentTest() throws Exception {
        Long assignmentId = createDeletedAssignment();

        expectNotFound(send(get(assignmentUrl(assignmentId))));
    }

    @Test
    @DisplayName("없는 과제를 학생용 상세로 조회하면 404로 거절한다")
    void studentDetailUnknownAssignmentTest() throws Exception {
        expectNotFound(send(get(studentDetailUrl(UNKNOWN_ID))));
    }

    @Test
    @DisplayName("삭제된 과제를 학생용 상세로 조회하면 404로 거절한다")
    void studentDetailDeletedAssignmentTest() throws Exception {
        Long assignmentId = createDeletedAssignment();

        expectNotFound(send(get(studentDetailUrl(assignmentId))));
    }

    @Test
    @DisplayName("없는 과제를 복원하면 404로 거절한다")
    void restoreUnknownAssignmentTest() throws Exception {
        expectNotFound(send(patch(assignmentUrl(UNKNOWN_ID) + "/restore")));
    }

    @Test
    @DisplayName("삭제되지 않은 과제를 복원하면 409로 거절한다")
    void restoreActiveAssignmentTest() throws Exception {
        Long assignmentId = createAssignment();

        send(patch(assignmentUrl(assignmentId) + "/restore"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSIGNMENT_NOT_DELETED"));
    }

    private void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSIGNMENT_NOT_FOUND"));
    }

    private String assignmentUrl(Long assignmentId) {
        return "/api/v1/class/" + classId + "/assignments/" + assignmentId;
    }

    private String studentDetailUrl(Long assignmentId) {
        return "/api/v1/class/"
                + classId
                + "/submissions/student/student@edumeet.test/assignment/"
                + assignmentId;
    }

    private Long createDeletedAssignment() throws Exception {
        Long assignmentId = createAssignment();
        send(delete(assignmentUrl(assignmentId))).andExpect(status().isNoContent());
        return assignmentId;
    }

    private Long createAssignment() throws Exception {
        String body =
                send(
                                post("/api/v1/class/" + classId + "/assignments"),
                                Map.of(
                                        "title",
                                        "1주차 과제",
                                        "description",
                                        "변수 정리",
                                        "createdByEmail",
                                        OWNER_EMAIL,
                                        "createdByName",
                                        "방장"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return Long.valueOf(body);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return send(
                request.contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result =
                mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, ownerToken));
        entityManager.flush();
        entityManager.clear();
        return result;
    }
}
