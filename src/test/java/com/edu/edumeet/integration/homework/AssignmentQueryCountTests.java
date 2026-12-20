package com.edu.edumeet.integration.homework;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.InviteStatus;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.QueryCounter;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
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
@DisplayName("과제 쿼리 수 테스트")
class AssignmentQueryCountTests {

    private static final String OWNER_EMAIL = "owner@edumeet.test";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private EntityManager entityManager;

    @Autowired private EntityManagerFactory entityManagerFactory;

    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private String ownerToken;
    private Long ownerId;
    private Homework few;
    private Homework many;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        few = homework(2);
        many = homework(5);
    }

    @Test
    @Disabled("#73 제출현황마다 제출 파일을 지연 로딩한다")
    @DisplayName("과제 목록 조회의 쿼리 수는 과제 수와 학생 수에 무관하다")
    void listTest() throws Exception {
        assertThat(queries(ownerToken, many.base())).isEqualTo(queries(ownerToken, few.base()));
    }

    @Test
    @Disabled("#73 제출현황마다 제출 파일을 지연 로딩한다")
    @DisplayName("과제 상세 조회의 쿼리 수는 제출 수와 무관하다")
    void detailTest() throws Exception {
        assertThat(queries(ownerToken, many.detail())).isEqualTo(queries(ownerToken, few.detail()));
    }

    @Test
    @Disabled("#73 과제마다 제출을 따로 조회한다")
    @DisplayName("학생별 과제 목록 조회의 쿼리 수는 과제 수와 무관하다")
    void studentListTest() throws Exception {
        assertThat(queries(many.studentToken(), many.studentList()))
                .isEqualTo(queries(few.studentToken(), few.studentList()));
    }

    private Homework homework(int size) throws Exception {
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
        Long classId =
                classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).stream()
                        .mapToLong(classRoom -> classRoom.getId())
                        .max()
                        .orElseThrow();
        List<String> emails = new ArrayList<>();
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            String email = "student" + size + "-" + i + "@edumeet.test";
            emails.add(email);
            tokens.add(join(classId, email));
        }
        List<Long> assignmentIds = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            assignmentIds.add(createAssignment(classId));
        }
        for (Long assignmentId : assignmentIds) {
            for (int i = 0; i < size; i++) {
                submit(classId, assignmentId, tokens.get(i), emails.get(i));
            }
        }
        return new Homework(classId, assignmentIds.get(0), emails.get(0), tokens.get(0));
    }

    private String join(Long classId, String email) throws Exception {
        String token = TestTokens.bearer(memberRepository, jwtService, email);
        send(
                ownerToken,
                post("/api/v1/classroom/" + classId + "/invite"),
                Map.of("emails", List.of(email)));
        send(
                token,
                patch("/api/v1/classroom/status"),
                Map.of("classId", classId, "status", InviteStatus.ACCEPTED.name()));
        return token;
    }

    private Long createAssignment(Long classId) throws Exception {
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

    private void submit(Long classId, Long assignmentId, String token, String email)
            throws Exception {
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
                        List.of(
                                Map.of("uuid", email + "-1", "fileName", "a.pdf"),
                                Map.of("uuid", email + "-2", "fileName", "b.pdf"))));
    }

    private long queries(String token, String url) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return new QueryCounter(entityManagerFactory)
                .count(
                        () ->
                                mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token))
                                        .andExpect(status().isOk()));
    }

    private ResultActions send(String token, MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result =
                mockMvc.perform(
                        request.header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)));
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private record Homework(
            Long classId, Long assignmentId, String studentEmail, String studentToken) {

        String base() {
            return "/api/v1/class/" + classId + "/assignments";
        }

        String detail() {
            return base() + "/" + assignmentId;
        }

        String studentList() {
            return "/api/v1/class/"
                    + classId
                    + "/submissions/student/"
                    + studentEmail
                    + "/assignments";
        }
    }
}
