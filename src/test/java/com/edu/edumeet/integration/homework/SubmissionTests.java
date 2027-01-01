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

        submit(studentToken, assignmentId, "첫 제출", "f-1", "f-2").andExpect(status().isCreated());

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
        submit(studentToken, assignmentId, "첫 제출", "f-1", "f-2");

        submit(studentToken, assignmentId, "두 번째 제출", "f-3").andExpect(status().isCreated());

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
        submit(studentToken, assignmentId, "첫 제출", "f-1", "f-2");

        submit(studentToken, assignmentId, "두 번째 제출", "f-3");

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
        submit(studentToken, assignmentId, "첫 제출", "f-1", "f-2");

        submit(studentToken, assignmentId, "두 번째 제출", "f-3");

        send(studentToken, get("/api/v1/class/" + classId + "/submissions/me/assignments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(assignmentId));
    }

    @Test
    @Disabled("#56 제출 파일 행이 2배로 저장된다")
    @DisplayName("파일 2개를 붙여 제출하면 파일 행은 2개다")
    void submissionFileRowsTest() throws Exception {
        Long assignmentId = createAssignment();

        submit(studentToken, assignmentId, "첫 제출", "f-1", "f-2").andExpect(status().isCreated());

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

        submit(lateToken, assignmentId, "늦은 제출", "f-9").andExpect(status().isCreated());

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

    @Test
    @DisplayName("과제 목록과 상세에서 학생은 본인 현황만, 방장은 전체 현황을 본다")
    void visibleStatusTest() throws Exception {
        join(LATE_EMAIL, lateToken);
        Long assignmentId = createAssignment();
        submit(studentToken, assignmentId, "첫 제출", "f-1").andExpect(status().isCreated());
        String list = "/api/v1/class/" + classId + "/assignments";

        for (String url : List.of(list, list + "/" + assignmentId)) {
            send(lateToken, get(url))
                    .andExpect(status().isOk())
                    .andExpect(
                            jsonPath("$..studentSubmissionStatuses[*].studentEmail")
                                    .value(contains(LATE_EMAIL)))
                    .andExpect(jsonPath("$..submissionFiles[*]").isEmpty());
            send(ownerToken, get(url))
                    .andExpect(status().isOk())
                    .andExpect(
                            jsonPath("$..studentSubmissionStatuses[*].studentEmail")
                                    .value(containsInAnyOrder(STUDENT_EMAIL, LATE_EMAIL)));
        }
    }

    @Test
    @DisplayName("학생은 /me로, 방장은 회원 id로 그 학생의 현황만 본다")
    void studentStatusTest() throws Exception {
        join(LATE_EMAIL, lateToken);
        Long assignmentId = createAssignment();
        submit(studentToken, assignmentId, "첫 제출", "f-1").andExpect(status().isCreated());
        String base = "/api/v1/class/" + classId + "/submissions";
        Long studentId = memberRepository.findByEmail(STUDENT_EMAIL).orElseThrow().getId();
        Long ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();

        for (String path : List.of("/assignments", "/assignments/" + assignmentId)) {
            for (ResultActions result :
                    List.of(
                            send(studentToken, get(base + "/me" + path)),
                            send(ownerToken, get(base + "/students/" + studentId + path)))) {
                result.andExpect(status().isOk())
                        .andExpect(
                                jsonPath("$..studentSubmissionStatuses[*].studentEmail")
                                        .value(contains(STUDENT_EMAIL)))
                        .andExpect(
                                jsonPath("$..studentSubmissionStatuses[*].status")
                                        .value(contains("SUBMITTED")));
            }
            send(ownerToken, get(base + "/me" + path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$..studentSubmissionStatuses[*]").isEmpty());
            send(ownerToken, get(base + "/students/" + ownerId + path))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CLASS_MEMBER_NOT_FOUND"));
        }
    }

    @Test
    @DisplayName("다른 클래스의 경로로는 과제를 조회하거나 지우거나 복원하거나 제출할 수 없다")
    void otherClassPathTest() throws Exception {
        Long assignmentId = createAssignment();
        send(
                lateToken,
                post("/api/v1/classroom"),
                Map.of("title", "다른 반", "description", "설명", "limit", 30, "tags", List.of()));
        Long lateId = memberRepository.findByEmail(LATE_EMAIL).orElseThrow().getId();
        Long otherClassId =
                classRepository.findAllByMemberIdAndIsDeletedFalse(lateId).get(0).getId();
        send(
                lateToken,
                post("/api/v1/classroom/" + otherClassId + "/invite"),
                Map.of("emails", List.of(STUDENT_EMAIL)));
        send(
                studentToken,
                patch("/api/v1/classroom/status"),
                Map.of("classId", otherClassId, "status", InviteStatus.ACCEPTED.name()));
        String base = "/api/v1/class/" + otherClassId;

        for (ResultActions result :
                List.of(
                        send(lateToken, get(base + "/assignments/" + assignmentId)),
                        send(lateToken, delete(base + "/assignments/" + assignmentId)),
                        send(lateToken, patch(base + "/assignments/" + assignmentId + "/restore")),
                        send(
                                studentToken,
                                get(base + "/submissions/me/assignments/" + assignmentId)),
                        send(
                                studentToken,
                                post(base + "/submissions/assignment/" + assignmentId),
                                Map.of(
                                        "content",
                                        "제출",
                                        "attachmentFiles",
                                        List.of(Map.of("uuid", "f-1", "fileName", "a.pdf")))))) {
            result.andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ASSIGNMENT_NOT_FOUND"));
        }

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select count(*) from submission where assignment_id = ?",
                                Long.class,
                                assignmentId))
                .isZero();
        detail(assignmentId).andExpect(status().isOk());
    }

    @Test
    @DisplayName("지운 과제에는 제출할 수 없고 다시 지울 수도 없다")
    void deletedAssignmentTest() throws Exception {
        Long assignmentId = createAssignment();
        String url = "/api/v1/class/" + classId + "/assignments/" + assignmentId;
        send(ownerToken, delete(url)).andExpect(status().isNoContent());

        submit(studentToken, assignmentId, "제출", "f-1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSIGNMENT_NOT_FOUND"));
        send(ownerToken, delete(url)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("만든 사람과 제출자, 올린 사람은 본문이 아니라 토큰의 회원으로 저장된다")
    void identityTest() throws Exception {
        jdbcTemplate.update("update member set nickname = '학생1' where email = ?", STUDENT_EMAIL);
        Long assignmentId = createAssignment();

        send(
                        studentToken,
                        post(
                                "/api/v1/class/"
                                        + classId
                                        + "/submissions/assignment/"
                                        + assignmentId),
                        Map.of(
                                "classMemberEmail",
                                LATE_EMAIL,
                                "content",
                                "제출",
                                "attachmentFiles",
                                List.of(
                                        Map.of(
                                                "uuid",
                                                "f-1",
                                                "fileName",
                                                "a.pdf",
                                                "uploadedBy",
                                                LATE_EMAIL))))
                .andExpect(status().isCreated());

        assertThat(
                        jdbcTemplate.queryForMap(
                                "select class_member_email, class_member_name from submission where assignment_id = ?",
                                assignmentId))
                .containsEntry("class_member_email", STUDENT_EMAIL)
                .containsEntry("class_member_name", "학생1");
        assertThat(
                        jdbcTemplate.queryForList(
                                "select uploaded_by from submission_file_upload", String.class))
                .isNotEmpty()
                .containsOnly(STUDENT_EMAIL);
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select created_by_email from assignment where id = ?",
                                String.class,
                                assignmentId))
                .isEqualTo(OWNER_EMAIL);
    }

    @Test
    @DisplayName("과제 설명과 제출 내용이 20000자를 넘으면 400")
    void tooLongTest() throws Exception {
        Long assignmentId = createAssignment();
        String tooLong = "가".repeat(20001);

        send(
                        ownerToken,
                        post("/api/v1/class/" + classId + "/assignments"),
                        Map.of("title", "과제", "description", tooLong))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("description"));
        submit(studentToken, assignmentId, tooLong, "f-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("content"));
        submit(studentToken, assignmentId, "가".repeat(20000), "f-1")
                .andExpect(status().isCreated());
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
                                Map.of("title", "1주차 과제", "description", "변수 정리"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return Long.valueOf(body);
    }

    private ResultActions submit(String token, Long assignmentId, String content, String... uuids)
            throws Exception {
        List<Map<String, String>> files =
                Arrays.stream(uuids)
                        .map(uuid -> Map.of("uuid", uuid, "fileName", uuid + ".pdf"))
                        .toList();
        return send(
                token,
                post("/api/v1/class/" + classId + "/submissions/assignment/" + assignmentId),
                Map.of("content", content, "attachmentFiles", files));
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
