package com.edu.edumeet.integration.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.InviteStatus;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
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
@DisplayName("인가 결함 재현 테스트")
class AuthorizationTests {

    private static final String OWNER_EMAIL = "owner@edumeet.test";
    private static final String STUDENT_EMAIL = "student@edumeet.test";
    private static final String OTHER_EMAIL = "other@edumeet.test";
    private static final String OUTSIDER_EMAIL = "outsider@edumeet.test";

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
    private String otherToken;
    private String outsiderToken;
    private Long classId;
    private String boardBase;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        studentToken = TestTokens.bearer(memberRepository, jwtService, STUDENT_EMAIL);
        otherToken = TestTokens.bearer(memberRepository, jwtService, OTHER_EMAIL);
        outsiderToken = TestTokens.bearer(memberRepository, jwtService, OUTSIDER_EMAIL);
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
        boardBase = "/api/v1/class/" + classId + "/boards";
        join(STUDENT_EMAIL, studentToken);
        join(OTHER_EMAIL, otherToken);
    }

    @Test
    @DisplayName("학생은 클래스 상세를 조회할 수 있다")
    void studentClassDetailTest() throws Exception {
        send(studentToken, get("/api/v1/classroom/" + classId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classId").value(classId));
    }

    @Test
    @DisplayName("방장은 과제를 만들 수 있다")
    void ownerCreateAssignmentTest() throws Exception {
        createAssignment(ownerToken).andExpect(status().is2xxSuccessful());

        assertThat(assignmentCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("익명은 클래스 상세를 조회할 수 없다")
    void anonymousClassDetailTest() throws Exception {
        anonymous(get("/api/v1/classroom/" + classId)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("익명은 게시글 목록을 조회할 수 없다")
    void anonymousBoardListTest() throws Exception {
        anonymous(get(boardBase)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("익명은 과제 목록을 조회할 수 없다")
    void anonymousAssignmentListTest() throws Exception {
        anonymous(get("/api/v1/class/" + classId + "/assignments"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("비멤버는 클래스 상세를 조회할 수 없다")
    void outsiderClassDetailTest() throws Exception {
        send(outsiderToken, get("/api/v1/classroom/" + classId)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("비멤버는 게시글 목록을 조회할 수 없다")
    void outsiderBoardListTest() throws Exception {
        send(outsiderToken, get(boardBase)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("비멤버는 게시글을 쓸 수 없다")
    void outsiderCreateBoardTest() throws Exception {
        send(
                        outsiderToken,
                        post(boardBase),
                        Map.of("title", "남의 글", "content", "내용", "writer", OUTSIDER_EMAIL))
                .andExpect(status().isForbidden());

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select count(*) from board where class_id = ?",
                                Long.class,
                                classId))
                .isZero();
    }

    @Test
    @DisplayName("학생은 과제를 만들 수 없다")
    void studentCreateAssignmentTest() throws Exception {
        createAssignment(studentToken).andExpect(status().isForbidden());

        assertThat(assignmentCount()).isZero();
    }

    @Test
    @DisplayName("학생은 카테고리 추천 기준값을 바꿀 수 없다")
    void studentThresholdTest() throws Exception {
        String categoryBase = "/api/classes/" + classId + "/categories";
        Long categoryId =
                readId(
                        send(
                                ownerToken,
                                post(categoryBase),
                                Map.of(
                                        "categoryName",
                                        "질문",
                                        "createdBy",
                                        OWNER_EMAIL,
                                        "active",
                                        true)),
                        "id");

        send(
                        studentToken,
                        patch(categoryBase + "/" + categoryId + "/threshold")
                                .param("threshold", "3"))
                .andExpect(status().isForbidden());

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select recommend_threshold from board_category where id = ?",
                                Integer.class,
                                categoryId))
                .isEqualTo(10);
    }

    @Test
    @DisplayName("비멤버는 멤버 목록을 조회할 수 없다")
    void outsiderMembersTest() throws Exception {
        send(outsiderToken, get("/api/v1/classroom/" + classId + "/members"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("비멤버는 강의 토큰을 받을 수 없다")
    void outsiderMeetingTokenTest() throws Exception {
        send(
                        outsiderToken,
                        post("/api/v1/meetingroom/token"),
                        Map.of("title", "1교시", "description", "변수와 타입", "classId", classId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("학생은 다른 학생의 게시글을 고칠 수 없다")
    void studentModifyOthersBoardTest() throws Exception {
        Long boardId = createBoard(otherToken, OTHER_EMAIL);

        modifyBoard(studentToken, boardId, STUDENT_EMAIL).andExpect(status().isForbidden());

        assertThat(titleOf(boardId)).isEqualTo("첫 글");
    }

    @Test
    @DisplayName("방장도 학생의 게시글은 고칠 수 없다")
    void ownerModifyStudentBoardTest() throws Exception {
        Long boardId = createBoard(studentToken, STUDENT_EMAIL);

        modifyBoard(ownerToken, boardId, OWNER_EMAIL).andExpect(status().isForbidden());

        assertThat(titleOf(boardId)).isEqualTo("첫 글");
    }

    @Test
    @DisplayName("학생은 다른 학생의 댓글을 지울 수 없다")
    void studentRemoveOthersReplyTest() throws Exception {
        Long boardId = createBoard(otherToken, OTHER_EMAIL);
        String replyBase = boardBase + "/" + boardId + "/replies";
        Long replyId =
                readId(
                        send(
                                otherToken,
                                post(replyBase),
                                Map.of(
                                        "boardId",
                                        boardId,
                                        "replyText",
                                        "첫 댓글",
                                        "replayer",
                                        OTHER_EMAIL)),
                        "reply_id");

        send(studentToken, delete(replyBase + "/" + replyId)).andExpect(status().isForbidden());

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select deleted_at is null from reply where id = ?",
                                Boolean.class,
                                replyId))
                .isTrue();
    }

    @Test
    @DisplayName("본문의 writer에 다른 학생을 적어도 그 학생의 글로 저장되지 않는다")
    void forgedWriterTest() throws Exception {
        Long boardId = createBoard(studentToken, OTHER_EMAIL);

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select writer from board where id = ?", String.class, boardId))
                .isNotEqualTo(OTHER_EMAIL);
    }

    @Test
    @DisplayName("학생은 글을 공지나 추천 글로 지정할 수 없다")
    void studentPinTest() throws Exception {
        Long boardId = createBoard(studentToken, STUDENT_EMAIL);

        for (String boardType : List.of("NOTICE", "RECOMMENDED")) {
            Map<String, Object> body =
                    Map.of("title", "첫 글", "content", "내용", "boardType", boardType);
            send(studentToken, post(boardBase), body).andExpect(status().isForbidden());
            send(studentToken, put(boardBase + "/" + boardId), body)
                    .andExpect(status().isForbidden());
            send(ownerToken, post(boardBase), body).andExpect(status().isCreated());
        }
    }

    @Test
    @DisplayName("학생은 추천 글이 된 본인 글을 고칠 수 있다")
    void studentModifyRecommendedTest() throws Exception {
        Long boardId = createBoard(studentToken, STUDENT_EMAIL);
        jdbcTemplate.update("update board set board_type = 'RECOMMENDED' where id = ?", boardId);

        send(
                        studentToken,
                        put(boardBase + "/" + boardId),
                        Map.of("title", "고친 글", "content", "내용", "boardType", "RECOMMENDED"))
                .andExpect(status().isOk());

        assertThat(titleOf(boardId)).isEqualTo("고친 글");
    }

    @Test
    @DisplayName("본문의 classMemberEmail에 다른 학생을 적어도 요청한 학생의 제출로 기록된다")
    void forgedSubmitterTest() throws Exception {
        Long assignmentId = readAssignmentId(createAssignment(ownerToken));

        submit(studentToken, OTHER_EMAIL, assignmentId);

        send(ownerToken, get("/api/v1/class/" + classId + "/assignments/" + assignmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath(statusOf(OTHER_EMAIL)).value(contains("NOT_SUBMITTED")))
                .andExpect(jsonPath(statusOf(STUDENT_EMAIL)).value(contains("SUBMITTED")));
    }

    @Test
    @DisplayName("학생은 경로에 다른 학생의 회원 id를 넣어 그 학생의 제출을 조회할 수 없다")
    void othersSubmissionsByPathTest() throws Exception {
        Long assignmentId = readAssignmentId(createAssignment(ownerToken));
        submit(otherToken, OTHER_EMAIL, assignmentId);

        send(
                        studentToken,
                        get(
                                "/api/v1/class/"
                                        + classId
                                        + "/submissions/students/"
                                        + memberRepository
                                                .findByEmail(OTHER_EMAIL)
                                                .orElseThrow()
                                                .getId()
                                        + "/assignments"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("/debug/oauth2는 없다")
    void oauth2DebugTest() throws Exception {
        send(ownerToken, get("/debug/oauth2")).andExpect(status().isNotFound());
    }

    @Test
    @Disabled("#64 썸네일 디버그 엔드포인트가 익명에게 열려 있다")
    @DisplayName("썸네일 임시 저장소 디버그 엔드포인트는 없다")
    void thumbnailStorageDebugTest() throws Exception {
        anonymous(get("/api/v1/classroom/thumbnail/debug/storage"))
                .andExpect(status().isNotFound());
    }

    @Test
    @Disabled("#64 썸네일 디버그 엔드포인트가 익명에게 열려 있다")
    @DisplayName("썸네일 uuid 디버그 엔드포인트는 없다")
    void thumbnailUuidDebugTest() throws Exception {
        anonymous(get("/api/v1/classroom/thumbnail/debug/missing-uuid"))
                .andExpect(status().isNotFound());
    }

    @Test
    @Disabled("#65 업로드가 공개 ACL을 붙인다")
    @DisplayName("업로드용 presigned URL은 공개 ACL을 서명하지 않는다")
    void presignedUrlAclTest() throws Exception {
        send(
                        ownerToken,
                        post("/api/v1/upload/presigned-url")
                                .param("domain", "board")
                                .param("fileName", "a.png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presignedUrl").value(not(containsString("x-amz-acl"))));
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

    private Long createBoard(String token, String writer) throws Exception {
        return readId(
                send(
                        token,
                        post(boardBase),
                        Map.of("title", "첫 글", "content", "내용", "writer", writer)),
                "id");
    }

    private ResultActions modifyBoard(String token, Long boardId, String writer) throws Exception {
        return send(
                token,
                put(boardBase + "/" + boardId),
                Map.of("title", "고친 글", "content", "고친 내용", "writer", writer));
    }

    private String titleOf(Long boardId) {
        return jdbcTemplate.queryForObject(
                "select title from board where id = ?", String.class, boardId);
    }

    private ResultActions createAssignment(String token) throws Exception {
        return send(
                token,
                post("/api/v1/class/" + classId + "/assignments"),
                Map.of(
                        "title",
                        "1주차 과제",
                        "description",
                        "변수 정리",
                        "createdByEmail",
                        OWNER_EMAIL,
                        "createdByName",
                        "방장"));
    }

    private Long readAssignmentId(ResultActions result) throws Exception {
        return Long.valueOf(result.andReturn().getResponse().getContentAsString());
    }

    private long assignmentCount() {
        return jdbcTemplate.queryForObject(
                "select count(*) from assignment where class_id = ?", Long.class, classId);
    }

    private void submit(String token, String email, Long assignmentId) throws Exception {
        send(
                token,
                post("/api/v1/class/" + classId + "/submissions/assignment/" + assignmentId),
                Map.of(
                        "classMemberEmail",
                        email,
                        "classMemberName",
                        "학생",
                        "content",
                        "제출",
                        "attachmentFiles",
                        List.of(Map.of("uuid", "f-1", "fileName", "a.pdf"))));
    }

    private String statusOf(String email) {
        return "$.studentSubmissionStatuses[?(@.studentEmail == '" + email + "')].status";
    }

    private Long readId(ResultActions result, String field) throws Exception {
        return objectMapper
                .readTree(result.andReturn().getResponse().getContentAsString())
                .get(field)
                .asLong();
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
        return perform(request.header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions anonymous(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result = mockMvc.perform(request);
        entityManager.flush();
        entityManager.clear();
        return result;
    }
}
