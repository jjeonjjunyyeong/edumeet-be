package com.edu.edumeet.integration.auth;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.ClassMember;
import com.edu.edumeet.classroom.domain.ClassRoom;
import com.edu.edumeet.classroom.repository.ClassMemberRepository;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
                            204));

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private ClassMemberRepository classMemberRepository;

    @Autowired private EntityManager entityManager;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;
    private String outsiderToken;
    private ClassRoom classRoom;
    private Member otherStudent;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        studentToken = TestTokens.bearer(memberRepository, jwtService, STUDENT_EMAIL);
        outsiderToken = TestTokens.bearer(memberRepository, jwtService, OUTSIDER_EMAIL);
        TestTokens.bearer(memberRepository, jwtService, OTHER_EMAIL);
        otherStudent = find(OTHER_EMAIL);
        classRoom =
                classRepository.save(
                        ClassRoom.builder().member(find(OWNER_EMAIL)).title("자바 기초").build());
        join(find(STUDENT_EMAIL));
        join(otherStudent);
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
                        .replace("{memberId}", otherStudent.getId().toString());
        return mockMvc.perform(
                request(HttpMethod.valueOf(endpoint[0]), path)
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(permission.body()));
    }

    private record Permission(String endpoint, String body, int outsider, int student, int owner) {}
}
