package com.edu.edumeet.integration.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.ClassRoom;
import com.edu.edumeet.classroom.domain.InviteStatus;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.openvidu.domain.Meeting;
import com.edu.edumeet.openvidu.repository.MeetingRepository;
import com.edu.edumeet.openvidu.service.OpenviduService;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("화상 강의 토큰 발급·종료·목록 테스트")
class MeetingTests {

    private static final String BASE = "/api/v1/meetingroom";
    private static final String CLASS_BASE = "/api/v1/classroom";
    private static final String OWNER_EMAIL = "owner@edumeet.test";
    private static final String STUDENT_EMAIL = "student@edumeet.test";
    private static final String OUTSIDER_EMAIL = "outsider@edumeet.test";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private MeetingRepository meetingRepository;

    @MockitoSpyBean private OpenviduService openviduService;

    @Autowired private EntityManager entityManager;

    @Autowired private ObjectMapper objectMapper;

    @Value("${openvidu.livekit.api.secret}")
    private String livekitSecret;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;
    private String outsiderToken;
    private Long ownerId;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        studentToken = TestTokens.bearer(memberRepository, jwtService, STUDENT_EMAIL);
        outsiderToken = TestTokens.bearer(memberRepository, jwtService, OUTSIDER_EMAIL);
        ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
    }

    @Test
    @DisplayName("방장이 토큰을 받으면 방장 이메일로 서명된 입장 토큰과 강의 행이 생긴다")
    void ownerTokenTest() throws Exception {
        Long classId = createClass();

        JsonNode response = readJson(openMeeting(ownerToken, classId, "1교시"));

        assertThat(response.get("participantName").asText()).isEqualTo(OWNER_EMAIL);
        assertThat(response.get("url").asText()).isEqualTo("ws://localhost:7880");
        Claims claims = parseLivekitToken(response.get("token").asText());
        assertThat(claims.getSubject()).isEqualTo(OWNER_EMAIL);
        assertThat(claims.get("name", String.class)).isEqualTo(OWNER_EMAIL);
        Map<?, ?> video = claims.get("video", Map.class);
        assertThat(video.get("roomJoin")).isEqualTo(true);
        assertThat(video.get("room")).isEqualTo(response.get("roomName").asText());

        List<Meeting> meetings = meetingRepository.findAllSortedByNullFirst(classId);
        assertThat(meetings).hasSize(1);
        Meeting meeting = meetings.get(0);
        assertThat(meeting.getTitle()).isEqualTo("1교시");
        assertThat(meeting.getDescription()).isEqualTo("변수와 타입");
        assertThat(meeting.getStartTime()).isNotNull();
        assertThat(meeting.getEndTime()).isNull();
    }

    @Test
    @DisplayName("반 학생이 토큰을 받으면 학생 이메일로 서명된 입장 토큰이 나온다")
    void studentTokenTest() throws Exception {
        Long classId = createClass();
        join(classId);

        JsonNode response = readJson(openMeeting(studentToken, classId, "1교시"));

        assertThat(response.get("participantName").asText()).isEqualTo(STUDENT_EMAIL);
        Claims claims = parseLivekitToken(response.get("token").asText());
        assertThat(claims.getSubject()).isEqualTo(STUDENT_EMAIL);
        assertThat(claims.get("video", Map.class).get("room"))
                .isEqualTo(response.get("roomName").asText());
    }

    @Test
    @DisplayName("방장이 강의를 종료하면 종료 시각이 시작 시각 뒤로 기록된다")
    void endTest() throws Exception {
        Long classId = createClass();
        openMeeting(ownerToken, classId, "1교시");
        Long meetingId = meetingRepository.findAllSortedByNullFirst(classId).get(0).getId();

        send(ownerToken, patch(BASE + "/" + meetingId)).andExpect(status().isOk());

        Meeting meeting = meetingRepository.findById(meetingId).orElseThrow();
        assertThat(meeting.getEndTime()).isAfter(meeting.getStartTime());
    }

    @Test
    @DisplayName("강의 목록은 진행 중인 강의가 먼저, 그다음 늦게 끝난 순서로 방장과 학생에게 나온다")
    void listTest() throws Exception {
        Long classId = createClass();
        join(classId);
        ClassRoom classRoom = classRepository.findById(classId).orElseThrow();
        LocalDateTime base = LocalDateTime.of(2026, 1, 5, 9, 0);
        Long early = saveMeeting(classRoom, "1교시", base, base.plusHours(1));
        Long late = saveMeeting(classRoom, "2교시", base.plusHours(2), base.plusHours(3));
        Long ongoing = saveMeeting(classRoom, "3교시", base.plusHours(4), null);

        for (String token : List.of(ownerToken, studentToken)) {
            send(token, get(BASE + "/" + classId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].meetingId").value(ongoing))
                    .andExpect(jsonPath("$[1].meetingId").value(late))
                    .andExpect(jsonPath("$[2].meetingId").value(early))
                    .andExpect(jsonPath("$[1].title").value("2교시"));
        }
    }

    @Test
    @Disabled("#40 토큰을 요청할 때마다 강의 행이 생긴다")
    @DisplayName("방장이 연 강의에 학생이 같은 제목으로 토큰을 받아도 강의 행은 하나다")
    void joinDoesNotCreateMeetingTest() throws Exception {
        Long classId = createClass();
        join(classId);
        openMeeting(ownerToken, classId, "1교시");

        openMeeting(studentToken, classId, "1교시");

        assertThat(meetingRepository.findAllSortedByNullFirst(classId)).hasSize(1);
    }

    @Test
    @Disabled("#41 방 이름이 강의 제목이라 다른 반의 같은 제목 강의가 한 방에 모인다")
    @DisplayName("다른 반이 같은 제목으로 강의를 열면 방 이름이 다르다")
    void roomNamePerClassTest() throws Exception {
        Long firstClassId = createClass();
        Long secondClassId = createClass();

        String firstRoom =
                readJson(openMeeting(ownerToken, firstClassId, "1교시")).get("roomName").asText();
        String secondRoom =
                readJson(openMeeting(ownerToken, secondClassId, "1교시")).get("roomName").asText();

        assertThat(firstRoom).isNotEqualTo(secondRoom);
    }

    @Test
    @DisplayName("반 학생이 강의를 종료하면 403이고 강의는 계속된다")
    void studentEndTest() throws Exception {
        Long classId = createClass();
        join(classId);
        openMeeting(ownerToken, classId, "1교시");
        Long meetingId = meetingRepository.findAllSortedByNullFirst(classId).get(0).getId();

        send(studentToken, patch(BASE + "/" + meetingId)).andExpect(status().isForbidden());

        assertThat(meetingRepository.findById(meetingId).orElseThrow().getEndTime()).isNull();
    }

    @Test
    @DisplayName("반 밖의 회원이 강의를 종료하면 403이고 강의는 계속된다")
    void outsiderEndTest() throws Exception {
        Long classId = createClass();
        openMeeting(ownerToken, classId, "1교시");
        Long meetingId = meetingRepository.findAllSortedByNullFirst(classId).get(0).getId();

        send(outsiderToken, patch(BASE + "/" + meetingId)).andExpect(status().isForbidden());

        assertThat(meetingRepository.findById(meetingId).orElseThrow().getEndTime()).isNull();
    }

    @Test
    @DisplayName("삭제된 반에서 토큰을 요청하면 404이고 강의 행이 생기지 않는다")
    void tokenInDeletedClassTest() throws Exception {
        Long classId = createClass();
        deleteClass(classId);

        openMeetingRequest(ownerToken, classId, "1교시").andExpect(status().isNotFound());

        assertThat(meetingRepository.findAllSortedByNullFirst(classId)).isEmpty();
    }

    @Test
    @DisplayName("삭제된 반의 강의 목록을 조회하면 404")
    void listInDeletedClassTest() throws Exception {
        Long classId = createClass();
        deleteClass(classId);

        send(ownerToken, get(BASE + "/" + classId)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("삭제된 반의 요약을 조회하면 404")
    void summaryInDeletedClassTest() throws Exception {
        Long classId = createClass();
        deleteClass(classId);

        send(ownerToken, get("/api/v1/meeting/summary/" + classId))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("없는 반의 강의 목록을 조회하면 404")
    void listUnknownClassTest() throws Exception {
        send(ownerToken, get(BASE + "/" + Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLASS_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 강의를 종료하면 404")
    void endUnknownMeetingTest() throws Exception {
        send(ownerToken, patch(BASE + "/" + Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEETING_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 반에서 토큰을 요청하면 404")
    void tokenInUnknownClassTest() throws Exception {
        openMeetingRequest(ownerToken, Long.MAX_VALUE, "1교시")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLASS_NOT_FOUND"));
    }

    @Test
    @DisplayName("반 밖의 회원이 강의 목록을 조회하면 403")
    void outsiderListTest() throws Exception {
        Long classId = createClass();

        send(outsiderToken, get(BASE + "/" + classId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("입장 토큰 요청에 반이나 제목이 없거나 길이를 넘으면 400이고 강의 행이 생기지 않는다")
    void invalidTokenRequestTest() throws Exception {
        Long classId = createClass();
        Map<String, Map<String, Object>> invalid =
                Map.of(
                        "classId",
                        Map.of("title", "1교시"),
                        "title",
                        Map.of("classId", classId, "title", "가".repeat(101)),
                        "description",
                        Map.of("classId", classId, "title", "1교시", "description", "가".repeat(501)));

        for (var entry : invalid.entrySet()) {
            send(ownerToken, post(BASE + "/token"), entry.getValue())
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value(entry.getKey()));
        }
        send(ownerToken, post(BASE + "/token"), Map.of("classId", classId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("title"));

        assertThat(meetingRepository.findAllSortedByNullFirst(classId)).isEmpty();
    }

    @Test
    @DisplayName("방 정보는 로그인한 회원이면 조회하고 방이 없으면 404")
    void roomInfoTest() throws Exception {
        doReturn(Map.of("name", "1교시")).when(openviduService).getRoomInfo("1교시");
        doReturn(null).when(openviduService).getRoomInfo("없는 방");

        send(outsiderToken, get(BASE + "/room/{roomName}", "1교시")).andExpect(status().isOk());
        send(outsiderToken, get(BASE + "/room/{roomName}", "없는 방"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEETING_NOT_FOUND"));
    }

    private Long createClass() throws Exception {
        send(
                ownerToken,
                post(CLASS_BASE),
                Map.of(
                        "title",
                        "자바 기초",
                        "description",
                        "입문 강의",
                        "limit",
                        30,
                        "tags",
                        List.of("자바")));
        return classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).stream()
                .mapToLong(ClassRoom::getId)
                .max()
                .orElseThrow();
    }

    private void join(Long classId) throws Exception {
        send(
                ownerToken,
                post(CLASS_BASE + "/" + classId + "/invite"),
                Map.of("emails", List.of(STUDENT_EMAIL)));
        send(
                studentToken,
                patch(CLASS_BASE + "/status"),
                Map.of("classId", classId, "status", InviteStatus.ACCEPTED.name()));
    }

    private void deleteClass(Long classId) throws Exception {
        send(ownerToken, delete(CLASS_BASE + "/" + classId));
    }

    private ResultActions openMeetingRequest(String token, Long classId, String title)
            throws Exception {
        return send(
                token,
                post(BASE + "/token"),
                Map.of("title", title, "description", "변수와 타입", "classId", classId));
    }

    private ResultActions openMeeting(String token, Long classId, String title) throws Exception {
        return openMeetingRequest(token, classId, title).andExpect(status().isOk());
    }

    private Long saveMeeting(
            ClassRoom classRoom, String title, LocalDateTime startTime, LocalDateTime endTime) {
        return meetingRepository
                .save(
                        Meeting.builder()
                                .classRoom(classRoom)
                                .title(title)
                                .startTime(startTime)
                                .endTime(endTime)
                                .build())
                .getId();
    }

    private JsonNode readJson(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private Claims parseLivekitToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(livekitSecret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseClaimsJws(token)
                .getBody();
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
