package com.edu.edumeet.integration.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.ClassInvite;
import com.edu.edumeet.classroom.domain.ClassRoom;
import com.edu.edumeet.classroom.domain.InviteStatus;
import com.edu.edumeet.classroom.domain.Tag;
import com.edu.edumeet.classroom.repository.ClassInviteRepository;
import com.edu.edumeet.classroom.repository.ClassMemberRepository;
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
@DisplayName("클래스 개설·초대·수락·강퇴·삭제 테스트")
class ClassRoomTests {

    private static final String BASE = "/api/v1/classroom";
    private static final String OWNER_EMAIL = "owner@edumeet.test";
    private static final String STUDENT_EMAIL = "student@edumeet.test";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private ClassInviteRepository classInviteRepository;

    @Autowired private ClassMemberRepository classMemberRepository;

    @Autowired private EntityManager entityManager;

    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;
    private Long ownerId;
    private Long studentId;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        studentToken = TestTokens.bearer(memberRepository, jwtService, STUDENT_EMAIL);
        ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        studentId = memberRepository.findByEmail(STUDENT_EMAIL).orElseThrow().getId();
    }

    @Test
    @DisplayName("클래스를 개설하면 방장, 제목, 인원 제한, 태그가 저장된다")
    void createTest() throws Exception {
        ResultActions result =
                send(ownerToken, post(BASE), createBody()).andExpect(status().isCreated());

        List<ClassRoom> classRooms = classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId);
        assertThat(classRooms).hasSize(1);
        ClassRoom classRoom = classRooms.get(0);
        result.andExpect(jsonPath("$.classId").value(classRoom.getId()));
        assertThat(classRoom.getMember().getId()).isEqualTo(ownerId);
        assertThat(classRoom.getTitle()).isEqualTo("자바 기초");
        assertThat(classRoom.getDescription()).isEqualTo("입문 강의");
        assertThat(classRoom.getParticipantLimit()).isEqualTo(30);
        assertThat(classRoom.getTags()).extracting(Tag::getName).containsExactly("자바", "기초");
    }

    @Test
    @DisplayName("개설한 클래스가 내 클래스 목록과 상세 조회에 나온다")
    void myClassesAndDetailTest() throws Exception {
        Long classId = createClass();

        send(ownerToken, get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].classId").value(classId))
                .andExpect(jsonPath("$[0].title").value("자바 기초"));
        send(ownerToken, get(BASE + "/" + classId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classId").value(classId))
                .andExpect(jsonPath("$.participantLimit").value(30))
                .andExpect(jsonPath("$.tags[0]").value("자바"));
    }

    @Test
    @DisplayName("초대하면 APPLIED 초대가 생기고 학생의 초대 목록에 나온다")
    void inviteTest() throws Exception {
        Long classId = createClass();

        invite(classId).andExpect(status().isOk());

        assertThat(findInvite(classId).getStatus()).isEqualTo(InviteStatus.APPLIED);
        send(studentToken, get(BASE + "/invite"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].classId").value(classId));
    }

    @Test
    @DisplayName("초대를 수락하면 멤버가 되고 초대는 지워지며 참여한 반 목록에 나온다")
    void acceptTest() throws Exception {
        Long classId = createClass();
        invite(classId);

        respond(classId, InviteStatus.ACCEPTED).andExpect(status().isOk());

        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isTrue();
        assertThat(classInviteRepository.findByClassRoomIdAndInviteeId(classId, studentId))
                .isEmpty();
        send(studentToken, get(BASE + "/joined"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].classId").value(classId));
    }

    @Test
    @DisplayName("초대를 거절하면 DENIED가 되고 초대 목록에서 빠지며 멤버가 되지 않는다")
    void denyTest() throws Exception {
        Long classId = createClass();
        invite(classId);

        respond(classId, InviteStatus.DENIED).andExpect(status().isOk());

        assertThat(findInvite(classId).getStatus()).isEqualTo(InviteStatus.DENIED);
        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isFalse();
        send(studentToken, get(BASE + "/invite"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("멤버 목록은 방장이 먼저 나오고 그다음 학생이 나온다")
    void membersTest() throws Exception {
        Long classId = createClass();
        join(classId);

        send(ownerToken, get(BASE + "/" + classId + "/members"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].email").value(OWNER_EMAIL))
                .andExpect(jsonPath("$[1].memberId").value(studentId))
                .andExpect(jsonPath("$[1].email").value(STUDENT_EMAIL));
    }

    @Test
    @DisplayName("방장이 학생을 강제 퇴장시키면 멤버에서 빠진다")
    void evictTest() throws Exception {
        Long classId = createClass();
        join(classId);

        evict(classId).andExpect(status().isNoContent());

        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isFalse();
    }

    @Test
    @DisplayName("클래스를 삭제하면 삭제 표시가 되고 내 클래스 목록에서 빠진다")
    void deleteTest() throws Exception {
        Long classId = createClass();

        deleteClass(classId).andExpect(status().isNoContent());

        assertThat(classRepository.findById(classId).orElseThrow().getIsDeleted()).isTrue();
        send(ownerToken, get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @Disabled("#12 수락한 학생을 다시 초대해 수락하면 멤버 행이 하나 더 생긴다")
    @DisplayName("이미 멤버인 학생이 다시 받은 초대를 수락하면 409이고 멤버는 하나다")
    void acceptAgainAfterReinviteTest() throws Exception {
        Long classId = createClass();
        join(classId);
        invite(classId);

        respond(classId, InviteStatus.ACCEPTED).andExpect(status().isConflict());

        assertThat(classMemberRepository.findAllByClassRoomId(classId))
                .filteredOn(classMember -> classMember.getMember().getId().equals(studentId))
                .hasSize(1);
    }

    @Test
    @Disabled("#15 거절한 초대가 DENIED로 남아 재초대가 새 초대를 만들지 않는다")
    @DisplayName("거절한 학생을 다시 초대하면 초대가 APPLIED로 돌아오고 수락할 수 있다")
    void reinviteAfterDenialTest() throws Exception {
        Long classId = createClass();
        invite(classId);
        respond(classId, InviteStatus.DENIED);

        invite(classId).andExpect(status().isOk());

        assertThat(findInvite(classId).getStatus()).isEqualTo(InviteStatus.APPLIED);
        send(studentToken, get(BASE + "/invite"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].classId").value(classId));
        respond(classId, InviteStatus.ACCEPTED).andExpect(status().isOk());
        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isTrue();
    }

    @Test
    @DisplayName("삭제된 반에 학생을 초대하면 404이고 초대가 생기지 않는다")
    void inviteToDeletedClassTest() throws Exception {
        Long classId = createClass();
        deleteClass(classId);

        invite(classId).andExpect(status().isNotFound());

        assertThat(classInviteRepository.findByClassRoomIdAndInviteeId(classId, studentId))
                .isEmpty();
    }

    @Test
    @Disabled("#10 초대 수락이 삭제된 반을 거르지 않는다")
    @DisplayName("반이 삭제된 뒤 초대를 수락하면 404이고 멤버가 되지 않는다")
    void acceptAfterDeletionTest() throws Exception {
        Long classId = createClass();
        invite(classId);
        deleteClass(classId);

        respond(classId, InviteStatus.ACCEPTED).andExpect(status().isNotFound());

        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isFalse();
    }

    @Test
    @Disabled("#10 참여한 반 목록이 삭제된 반을 거르지 않는다")
    @DisplayName("참여한 반이 삭제되면 참여한 반 목록에서 빠진다")
    void joinedListAfterDeletionTest() throws Exception {
        Long classId = createClass();
        join(classId);
        deleteClass(classId);

        send(studentToken, get(BASE + "/joined"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("없는 클래스를 상세 조회하면 404")
    void classDetailNotFoundTest() throws Exception {
        send(ownerToken, get(BASE + "/" + Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLASS_NOT_FOUND"));
    }

    @Test
    @DisplayName("가입하지 않은 이메일을 초대하면 404이고 초대가 생기지 않는다")
    void inviteUnknownEmailTest() throws Exception {
        Long classId = createClass();

        send(
                        ownerToken,
                        post(BASE + "/" + classId + "/invite"),
                        Map.of("emails", List.of("nobody@edumeet.test")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));

        assertThat(classInviteRepository.findAll())
                .noneMatch(invite -> invite.getClassRoom().getId().equals(classId));
    }

    @Test
    @DisplayName("받은 초대 없이 수락하면 404이고 멤버가 되지 않는다")
    void acceptWithoutInviteTest() throws Exception {
        Long classId = createClass();

        respond(classId, InviteStatus.ACCEPTED)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVITE_NOT_FOUND"));

        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isFalse();
    }

    @Test
    @DisplayName("멤버가 아닌 학생을 강제 퇴장시키면 404")
    void evictNonMemberTest() throws Exception {
        Long classId = createClass();

        evict(classId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLASS_MEMBER_NOT_FOUND"));
    }

    @Test
    @DisplayName("방장이 아닌 회원이 초대, 강제 퇴장, 삭제를 하면 403이고 클래스는 그대로다")
    void notOwnerTest() throws Exception {
        Long classId = createClass();
        join(classId);

        send(
                        studentToken,
                        post(BASE + "/" + classId + "/invite"),
                        Map.of("emails", List.of(OWNER_EMAIL)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        send(studentToken, delete(BASE + "/" + classId + "/members/" + studentId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        send(studentToken, delete(BASE + "/" + classId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(classInviteRepository.findByClassRoomIdAndInviteeId(classId, ownerId)).isEmpty();
        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isTrue();
        assertThat(classRepository.findById(classId).orElseThrow().getIsDeleted()).isFalse();
    }

    @Test
    @DisplayName("거절한 초대를 수락하면 409이고 멤버가 되지 않는다")
    void acceptAfterDenialTest() throws Exception {
        Long classId = createClass();
        invite(classId);
        respond(classId, InviteStatus.DENIED);

        respond(classId, InviteStatus.ACCEPTED)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVITE_ALREADY_ANSWERED"));

        assertThat(classMemberRepository.existsByClassRoomIdAndMemberId(classId, studentId))
                .isFalse();
    }

    @Test
    @DisplayName("초대에 수락이나 거절이 아닌 상태로 응답하면 400이고 초대는 그대로다")
    void respondWithInvalidStatusTest() throws Exception {
        Long classId = createClass();
        invite(classId);

        respond(classId, InviteStatus.APPLIED)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(findInvite(classId).getStatus()).isEqualTo(InviteStatus.APPLIED);
    }

    @Test
    @DisplayName("방장이 자신을 강제 퇴장시키면 400")
    void evictOwnerTest() throws Exception {
        Long classId = createClass();

        send(ownerToken, delete(BASE + "/" + classId + "/members/" + ownerId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CANNOT_EVICT_OWNER"));
    }

    @Test
    @DisplayName("255자를 넘는 제목이나 태그로 개설하면 400이고 클래스가 생기지 않는다")
    void createTooLongTest() throws Exception {
        String tooLong = "가".repeat(256);

        send(ownerToken, post(BASE), Map.of("title", tooLong, "limit", 30))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value("title"));
        send(
                        ownerToken,
                        post(BASE),
                        Map.of("title", "자바 기초", "limit", 30, "tags", List.of("자바", tooLong)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("tags[1]"));

        assertThat(classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId)).isEmpty();
    }

    @Test
    @DisplayName("이메일 목록 없이 초대하면 400")
    void inviteWithoutEmailsTest() throws Exception {
        Long classId = createClass();

        send(ownerToken, post(BASE + "/" + classId + "/invite"), Map.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value("emails"));
    }

    private Long createClass() throws Exception {
        send(ownerToken, post(BASE), createBody());
        return classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).get(0).getId();
    }

    private Map<String, Object> createBody() {
        return Map.of(
                "title", "자바 기초", "description", "입문 강의", "limit", 30, "tags", List.of("자바", "기초"));
    }

    private ResultActions invite(Long classId) throws Exception {
        return send(
                ownerToken,
                post(BASE + "/" + classId + "/invite"),
                Map.of("emails", List.of(STUDENT_EMAIL)));
    }

    private ResultActions respond(Long classId, InviteStatus status) throws Exception {
        return send(
                studentToken,
                patch(BASE + "/status"),
                Map.of("classId", classId, "status", status.name()));
    }

    private void join(Long classId) throws Exception {
        invite(classId);
        respond(classId, InviteStatus.ACCEPTED);
    }

    private ResultActions evict(Long classId) throws Exception {
        return send(ownerToken, delete(BASE + "/" + classId + "/members/" + studentId));
    }

    private ResultActions deleteClass(Long classId) throws Exception {
        return send(ownerToken, delete(BASE + "/" + classId));
    }

    private ClassInvite findInvite(Long classId) {
        return classInviteRepository
                .findByClassRoomIdAndInviteeId(classId, studentId)
                .orElseThrow();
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
