package com.edu.edumeet.integration.homework;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.InviteStatus;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
@DisplayName("과제 제출 결함 재현 테스트")
class SubmissionTests {

    private static final String OWNER_EMAIL = "owner@edumeet.test";
    private static final String STUDENT_EMAIL = "student@edumeet.test";
    private static final String LATE_EMAIL = "late@edumeet.test";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private EntityManager entityManager;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;
    private String lateToken;
    private Long classId;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        studentToken = TestTokens.bearer(memberRepository, jwtService, STUDENT_EMAIL);
        lateToken = TestTokens.bearer(memberRepository, jwtService, LATE_EMAIL);
        Long ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        send(
                ownerToken,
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
        join(STUDENT_EMAIL, studentToken);
    }

    @Test
    @DisplayName("학생이 제출하면 과제 상세 현황에 제출한 파일과 함께 SUBMITTED로 나온다")
    void submitTest() throws Exception {
        Long assignmentId = createAssignment();

        submit(studentToken, STUDENT_EMAIL, assignmentId, "첫 제출", "f-1", "f-2")
                .andExpect(status().isCreated());

        detail(assignmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath(statusOf(STUDENT_EMAIL)).value(contains("SUBMITTED")))
                .andExpect(
                        jsonPath(filesOf(STUDENT_EMAIL)).value(containsInAnyOrder("f-1", "f-2")));
    }

    @Test
    @DisplayName("과제를 만들기 전부터 있던 학생이 제출하지 않으면 NOT_SUBMITTED로 나온다")
    void notSubmittedTest() throws Exception {
        Long assignmentId = createAssignment();

        detail(assignmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath(statusOf(STUDENT_EMAIL)).value(contains("NOT_SUBMITTED")));
    }

    @Test
    @Disabled("#55 다시 제출하면 제출 행이 하나 더 생긴다")
    @DisplayName("같은 학생이 다시 제출해도 제출 행은 하나이고 내용은 두 번째 것이다")
    void resubmitKeepsOneRowTest() throws Exception {
        Long assignmentId = createAssignment();
        submit(studentToken, STUDENT_EMAIL, assignmentId, "첫 제출", "f-1", "f-2");

        submit(studentToken, STUDENT_EMAIL, assignmentId, "두 번째 제출", "f-3")
                .andExpect(status().isCreated());

        assertThat(
                        jdbcTemplate.queryForList(
                                "select content from submission where assignment_id = ?",
                                String.class,
                                assignmentId))
                .containsExactly("두 번째 제출");
    }

    @Test
    @Disabled("#55 다시 제출하면 과제 상세가 중복 키로 실패해 본문이 빈 200이 나간다")
    @DisplayName("같은 학생이 다시 제출해도 과제 상세는 200이고 파일은 두 번째 것이다")
    void resubmitDetailTest() throws Exception {
        Long assignmentId = createAssignment();
        submit(studentToken, STUDENT_EMAIL, assignmentId, "첫 제출", "f-1", "f-2");

        submit(studentToken, STUDENT_EMAIL, assignmentId, "두 번째 제출", "f-3");

        detail(assignmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath(statusOf(STUDENT_EMAIL)).value(contains("SUBMITTED")))
                .andExpect(jsonPath(filesOf(STUDENT_EMAIL)).value(contains("f-3")));
    }

    @Test
    @Disabled("#55 다시 제출하면 학생별 과제 목록이 중복 키로 실패해 본문이 빈 200이 나간다")
    @DisplayName("같은 학생이 다시 제출해도 학생별 과제 목록은 200이다")
    void resubmitStudentListTest() throws Exception {
        Long assignmentId = createAssignment();
        submit(studentToken, STUDENT_EMAIL, assignmentId, "첫 제출", "f-1", "f-2");

        submit(studentToken, STUDENT_EMAIL, assignmentId, "두 번째 제출", "f-3");

        send(
                        studentToken,
                        get(
                                "/api/v1/class/"
                                        + classId
                                        + "/submissions/student/"
                                        + STUDENT_EMAIL
                                        + "/assignments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(assignmentId));
    }

    @Test
    @Disabled("#56 제출 파일 행이 2배로 저장된다")
    @DisplayName("파일 2개를 붙여 제출하면 파일 행은 2개다")
    void submissionFileRowsTest() throws Exception {
        Long assignmentId = createAssignment();

        submit(studentToken, STUDENT_EMAIL, assignmentId, "첫 제출", "f-1", "f-2")
                .andExpect(status().isCreated());

        assertThat(
                        jdbcTemplate.queryForList(
                                "select uuid from submission_file_upload", String.class))
                .containsExactlyInAnyOrder("f-1", "f-2");
    }

    @Test
    @Disabled("#57 과제를 만든 뒤 합류한 학생은 제출해도 현황에 나오지 않는다")
    @DisplayName("과제를 만든 뒤 합류한 학생이 제출하면 SUBMITTED로 나온다")
    void lateJoinerSubmittedTest() throws Exception {
        Long assignmentId = createAssignment();
        join(LATE_EMAIL, lateToken);

        submit(lateToken, LATE_EMAIL, assignmentId, "늦은 제출", "f-9").andExpect(status().isCreated());

        detail(assignmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath(statusOf(LATE_EMAIL)).value(contains("SUBMITTED")));
    }

    @Test
    @Disabled("#57 과제를 만든 뒤 합류한 학생은 현황에 나오지 않는다")
    @DisplayName("과제를 만든 뒤 합류한 학생이 제출하지 않으면 NOT_SUBMITTED로 나온다")
    void lateJoinerNotSubmittedTest() throws Exception {
        Long assignmentId = createAssignment();

        join(LATE_EMAIL, lateToken);

        detail(assignmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath(statusOf(LATE_EMAIL)).value(contains("NOT_SUBMITTED")));
    }

    @Test
    @Disabled("#57 퇴출된 학생이 현황에 남는다")
    @DisplayName("퇴출된 학생은 현황에서 빠진다")
    void evictedStudentTest() throws Exception {
        Long assignmentId = createAssignment();

        send(
                ownerToken,
                delete(
                        "/api/v1/classroom/"
                                + classId
                                + "/members/"
                                + memberRepository
                                        .findByEmail(STUDENT_EMAIL)
                                        .orElseThrow()
                                        .getId()));

        detail(assignmentId)
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath(
                                        "$.studentSubmissionStatuses[?(@.studentEmail == '"
                                                + STUDENT_EMAIL
                                                + "')]")
                                .isEmpty());
    }

    private void join(String email, String token) throws Exception {
        send(
                ownerToken,
                post("/api/v1/classroom/" + classId + "/invite"),
                Map.of("emails", List.of(email)));
        send(
                token,
                patch("/api/v1/classroom/status"),
                Map.of("classId", classId, "status", InviteStatus.ACCEPTED.name()));
    }

    private Long createAssignment() throws Exception {
        String body =
                send(
                                ownerToken,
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
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return Long.valueOf(body);
    }

    private ResultActions submit(
            String token, String email, Long assignmentId, String content, String... uuids)
            throws Exception {
        List<Map<String, String>> files =
                Arrays.stream(uuids)
                        .map(uuid -> Map.of("uuid", uuid, "fileName", uuid + ".pdf"))
                        .toList();
        return send(
                token,
                post("/api/v1/class/" + classId + "/submissions/assignment/" + assignmentId),
                Map.of(
                        "classMemberEmail",
                        email,
                        "classMemberName",
                        "학생",
                        "content",
                        content,
                        "attachmentFiles",
                        files));
    }

    private ResultActions detail(Long assignmentId) throws Exception {
        return send(ownerToken, get("/api/v1/class/" + classId + "/assignments/" + assignmentId));
    }

    private String statusOf(String email) {
        return "$.studentSubmissionStatuses[?(@.studentEmail == '" + email + "')].status";
    }

    private String filesOf(String email) {
        return "$.studentSubmissionStatuses[?(@.studentEmail == '"
                + email
                + "')].submissionFiles[*].uuid";
    }

    private ResultActions send(String token, MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return send(
                token,
                request.contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions send(String token, MockHttpServletRequestBuilder request)
            throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result = mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, token));
        entityManager.flush();
        entityManager.clear();
        return result;
    }
}
