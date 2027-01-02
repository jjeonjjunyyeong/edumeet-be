package com.edu.edumeet.integration.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.board.domain.Board;
import com.edu.edumeet.board.domain.BoardCategory;
import com.edu.edumeet.board.infrastructure.BoardCategoryJpaEntity;
import com.edu.edumeet.board.infrastructure.BoardCategoryJpaRepository;
import com.edu.edumeet.board.infrastructure.BoardJpaEntity;
import com.edu.edumeet.board.infrastructure.BoardJpaRepository;
import com.edu.edumeet.classroom.domain.ClassMember;
import com.edu.edumeet.classroom.domain.ClassRoom;
import com.edu.edumeet.classroom.repository.ClassMemberRepository;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.homework.domain.Assignment;
import com.edu.edumeet.homework.infrastructure.AssignmentJpaEntity;
import com.edu.edumeet.homework.infrastructure.AssignmentJpaRepository;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.openvidu.domain.Meeting;
import com.edu.edumeet.openvidu.repository.MeetingRepository;
import com.edu.edumeet.reply.infrastructure.ReplyJpaEntity;
import com.edu.edumeet.reply.infrastructure.ReplyJpaRepository;
import com.edu.edumeet.support.TestTokens;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("클래스 권한 표 테스트")
class ClassPermissionTests {

    private static final String OWNER_EMAIL = "owner@edumeet.test";
    private static final String STUDENT_EMAIL = "student@edumeet.test";
    private static final String OTHER_EMAIL = "other@edumeet.test";
    private static final String OUTSIDER_EMAIL = "outsider@edumeet.test";

    private static final List<Permission> PERMISSIONS =
            List.of(
                    new Permission("GET /api/v1/classroom/{classId}", "", 403, 200, 200),
                    new Permission("DELETE /api/v1/classroom/{classId}", "", 403, 403, 204),
                    new Permission(
                            "POST /api/v1/classroom/{classId}/invite",
                            "{\"emails\": [\"" + OUTSIDER_EMAIL + "\"]}",
                            403,
                            403,
                            200),
                    new Permission("GET /api/v1/classroom/{classId}/members", "", 403, 200, 200),
                    new Permission(
                            "DELETE /api/v1/classroom/{classId}/members/{memberId}",
                            "",
                            403,
                            403,
                            204),
                    new Permission("GET /api/classes/{classId}/categories", "", 403, 200, 200),
                    new Permission(
                            "GET /api/classes/{classId}/categories/roots", "", 403, 200, 200),
                    new Permission(
                            "GET /api/classes/{classId}/categories/{categoryId}/subcategories",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/classes/{classId}/categories/{categoryId}",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "POST /api/classes/{classId}/categories",
                            "{\"categoryName\": \"공지\"}",
                            403,
                            403,
                            201),
                    new Permission(
                            "PUT /api/classes/{classId}/categories/{categoryId}",
                            "{\"categoryName\": \"공지\"}",
                            403,
                            403,
                            200),
                    new Permission(
                            "DELETE /api/classes/{classId}/categories/{categoryId}",
                            "",
                            403,
                            403,
                            204),
                    new Permission(
                            "PATCH /api/classes/{classId}/categories/{categoryId}/move",
                            "",
                            403,
                            403,
                            200),
                    new Permission(
                            "PATCH /api/classes/{classId}/categories/{categoryId}/active?isActive=false",
                            "",
                            403,
                            403,
                            200),
                    new Permission(
                            "PATCH /api/classes/{classId}/categories/{categoryId}/threshold?threshold=3",
                            "",
                            403,
                            403,
                            200),
                    new Permission("GET /api/v1/class/{classId}/boards", "", 403, 200, 200),
                    new Permission(
                            "GET /api/v1/class/{classId}/boards/{boardId}", "", 403, 200, 200),
                    new Permission(
                            "POST /api/v1/class/{classId}/boards",
                            "{\"title\": \"글\", \"content\": \"내용\"}",
                            403,
                            201,
                            201),
                    new Permission(
                            "PUT /api/v1/class/{classId}/boards/{boardId}",
                            "{\"title\": \"글\", \"content\": \"내용\"}",
                            403,
                            200,
                            403),
                    new Permission(
                            "DELETE /api/v1/class/{classId}/boards/{boardId}", "", 403, 204, 204),
                    new Permission(
                            "PATCH /api/v1/class/{classId}/boards/{deletedBoardId}/restore",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "POST /api/v1/class/{classId}/boards/{boardId}/favorite",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "POST /api/v1/class/{classId}/boards/{boardId}/dislike",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/boards/{boardId}/replies",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/boards/{boardId}/replies/hierarchical",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}/children",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "POST /api/v1/class/{classId}/boards/{boardId}/replies",
                            "{\"replyText\": \"댓글\"}",
                            403,
                            201,
                            201),
                    new Permission(
                            "POST /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}/reply",
                            "{\"replyText\": \"댓글\"}",
                            403,
                            201,
                            201),
                    new Permission(
                            "PUT /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}",
                            "{\"replyText\": \"댓글\"}",
                            403,
                            200,
                            403),
                    new Permission(
                            "DELETE /api/v1/class/{classId}/boards/{boardId}/replies/{replyId}",
                            "",
                            403,
                            204,
                            204),
                    new Permission("GET /api/v1/class/{classId}/assignments", "", 403, 200, 200),
                    new Permission(
                            "GET /api/v1/class/{classId}/assignments/{assignmentId}",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "POST /api/v1/class/{classId}/assignments",
                            "{\"title\": \"과제\"}",
                            403,
                            403,
                            201),
                    new Permission(
                            "DELETE /api/v1/class/{classId}/assignments/{assignmentId}",
                            "",
                            403,
                            403,
                            204),
                    new Permission(
                            "PATCH /api/v1/class/{classId}/assignments/{deletedAssignmentId}/restore",
                            "",
                            403,
                            403,
                            200),
                    new Permission(
                            "POST /api/v1/class/{classId}/submissions/assignment/{assignmentId}",
                            "{\"attachmentFiles\": [{\"uuid\": \"u\", \"fileName\": \"a.pdf\"}]}",
                            403,
                            201,
                            403),
                    new Permission(
                            "GET /api/v1/class/{classId}/submissions/me/assignments",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/submissions/me/assignments/{assignmentId}",
                            "",
                            403,
                            200,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/submissions/students/{memberId}/assignments",
                            "",
                            403,
                            403,
                            200),
                    new Permission(
                            "GET /api/v1/class/{classId}/submissions/students/{memberId}/assignments/{assignmentId}",
                            "",
                            403,
                            403,
                            200),
                    new Permission(
                            "POST /api/v1/meetingroom/token",
                            "{\"title\": \"1교시\", \"classId\": {classId}}",
                            403,
                            200,
                            200),
                    new Permission("PATCH /api/v1/meetingroom/{meetingId}", "", 403, 403, 200),
                    new Permission("GET /api/v1/meetingroom/{classId}", "", 403, 200, 200),
                    new Permission("GET /api/v1/meeting/files/info/{meetingId}", "", 403, 200, 200),
                    new Permission(
                            "GET /api/v1/meeting/files/exists/{meetingId}", "", 403, 200, 200),
                    new Permission("GET /api/v1/meeting/summary/{classId}", "", 403, 200, 200));

    private static final List<Permission> STUDENT_OWN =
            PERMISSIONS.stream()
                    .filter(
                            permission ->
                                    permission
                                            .endpoint()
                                            .matches(
                                                    "(PUT|DELETE) .*/\\{(boardId|replyId)}|PATCH .*/\\{deletedBoardId}/restore"))
                    .toList();

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private ClassMemberRepository classMemberRepository;

    @Autowired private BoardCategoryJpaRepository categoryRepository;

    @Autowired private BoardJpaRepository boardRepository;

    @Autowired private ReplyJpaRepository replyRepository;

    @Autowired private AssignmentJpaRepository assignmentRepository;

    @Autowired private MeetingRepository meetingRepository;

    @Autowired private EntityManager entityManager;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;
    private String otherToken;
    private String outsiderToken;
    private ClassRoom classRoom;
    private Member otherStudent;
    private Long categoryId;
    private BoardJpaEntity board;
    private BoardJpaEntity deletedBoard;
    private Long replyId;
    private Long assignmentId;
    private Long meetingId;
    private Long deletedAssignmentId;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        studentToken = TestTokens.bearer(memberRepository, jwtService, STUDENT_EMAIL);
        outsiderToken = TestTokens.bearer(memberRepository, jwtService, OUTSIDER_EMAIL);
        otherToken = TestTokens.bearer(memberRepository, jwtService, OTHER_EMAIL);
        otherStudent = find(OTHER_EMAIL);
        classRoom =
                classRepository.save(
                        ClassRoom.builder().member(find(OWNER_EMAIL)).title("자바 기초").build());
        join(find(STUDENT_EMAIL));
        join(otherStudent);
        categoryId =
                categoryRepository
                        .save(
                                BoardCategoryJpaEntity.fromDomain(
                                        BoardCategory.builder()
                                                .categoryName("질문")
                                                .classId(classRoom.getId())
                                                .createdBy(OWNER_EMAIL)
                                                .isActive(true)
                                                .build()))
                        .getId();
        board = saveStudentBoard();
        deletedBoard = saveStudentBoard();
        deletedBoard.markDeleted();
        assignmentId = saveAssignment().getId();
        meetingId =
                meetingRepository
                        .save(
                                Meeting.builder()
                                        .classRoom(classRoom)
                                        .title("1교시")
                                        .startTime(LocalDateTime.of(2026, 1, 5, 9, 0))
                                        .build())
                        .getId();
        AssignmentJpaEntity deletedAssignment = saveAssignment();
        deletedAssignment.delete();
        deletedAssignmentId = deletedAssignment.getId();
        replyId =
                replyRepository
                        .save(
                                ReplyJpaEntity.builder()
                                        .board(board)
                                        .replyText("댓글")
                                        .replayer(STUDENT_EMAIL)
                                        .build())
                        .getId();
    }

    @ParameterizedTest
    @FieldSource("PERMISSIONS")
    @DisplayName("비멤버")
    void outsiderTest(Permission permission) throws Exception {
        send(outsiderToken, permission).andExpect(status().is(permission.outsider()));
    }

    @ParameterizedTest
    @FieldSource("PERMISSIONS")
    @DisplayName("학생")
    void studentTest(Permission permission) throws Exception {
        send(studentToken, permission).andExpect(status().is(permission.student()));
    }

    @ParameterizedTest
    @FieldSource("STUDENT_OWN")
    @DisplayName("학생은 다른 학생의 것에는 403")
    void otherStudentTest(Permission permission) throws Exception {
        send(otherToken, permission)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("학생 본인 것만 허용하는 칸은 다섯이다")
    void studentOwnTest() {
        assertThat(STUDENT_OWN).hasSize(5);
    }

    @ParameterizedTest
    @FieldSource("PERMISSIONS")
    @DisplayName("방장")
    void ownerTest(Permission permission) throws Exception {
        send(ownerToken, permission).andExpect(status().is(permission.owner()));
    }

    @ParameterizedTest
    @FieldSource("PERMISSIONS")
    @DisplayName("삭제된 클래스는 누구에게나 404")
    void deletedClassTest(Permission permission) throws Exception {
        classRoom.markAsDeleted();

        for (String token : List.of(outsiderToken, studentToken, ownerToken)) {
            send(token, permission)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CLASS_NOT_FOUND"));
        }
    }

    private AssignmentJpaEntity saveAssignment() {
        return assignmentRepository.save(
                AssignmentJpaEntity.fromDomain(
                        Assignment.builder()
                                .title("1주차 과제")
                                .classId(classRoom.getId())
                                .createdByEmail(OWNER_EMAIL)
                                .build()));
    }

    private BoardJpaEntity saveStudentBoard() {
        return boardRepository.save(
                BoardJpaEntity.fromDomain(
                        Board.builder()
                                .title("첫 글")
                                .content("내용")
                                .writer(STUDENT_EMAIL)
                                .classId(classRoom.getId())
                                .build()));
    }

    private Member find(String email) {
        return memberRepository.findByEmail(email).orElseThrow();
    }

    private void join(Member member) {
        classMemberRepository.save(
                ClassMember.builder().classRoom(classRoom).member(member).build());
    }

    private ResultActions send(String token, Permission permission) throws Exception {
        entityManager.flush();
        entityManager.clear();
        String[] endpoint = permission.endpoint().split(" ");
        String path =
                endpoint[1]
                        .replace("{classId}", classRoom.getId().toString())
                        .replace("{memberId}", otherStudent.getId().toString())
                        .replace("{categoryId}", categoryId.toString())
                        .replace("{boardId}", board.getId().toString())
                        .replace("{deletedBoardId}", deletedBoard.getId().toString())
                        .replace("{replyId}", replyId.toString())
                        .replace("{assignmentId}", assignmentId.toString())
                        .replace("{deletedAssignmentId}", deletedAssignmentId.toString())
                        .replace("{meetingId}", meetingId.toString());
        return mockMvc.perform(
                request(HttpMethod.valueOf(endpoint[0]), path)
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                permission
                                        .body()
                                        .replace("{classId}", classRoom.getId().toString())));
    }

    private record Permission(String endpoint, String body, int outsider, int student, int owner) {}
}
