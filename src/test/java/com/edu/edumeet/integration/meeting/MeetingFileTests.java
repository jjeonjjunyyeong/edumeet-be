package com.edu.edumeet.integration.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.domain.ClassMember;
import com.edu.edumeet.classroom.domain.ClassRoom;
import com.edu.edumeet.classroom.repository.ClassMemberRepository;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.ServiceKeyAuthenticationFilter;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.openvidu.domain.Meeting;
import com.edu.edumeet.openvidu.repository.MeetingRepository;
import com.edu.edumeet.support.TestTokens;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("강의 파일·요약본 API 테스트")
class MeetingFileTests {

    private static final String FILE_BASE = "/api/v1/meeting/files";
    private static final String SUMMARY_BASE = "/api/v1/meeting/summary";
    private static final Long UNKNOWN_ID = Long.MAX_VALUE;

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private MeetingRepository meetingRepository;

    @MockitoBean private S3Client s3Client;

    @Autowired private ClassMemberRepository classMemberRepository;

    @Value("${edumeet.summary.service-key}")
    private String serviceKey;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;
    private String outsiderToken;
    private ClassRoom classRoom;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, "owner@edumeet.test");
        outsiderToken = TestTokens.bearer(memberRepository, jwtService, "outsider@edumeet.test");
        studentToken = TestTokens.bearer(memberRepository, jwtService, "student@edumeet.test");
        classRoom = saveClass();
        classMemberRepository.save(
                ClassMember.builder()
                        .classRoom(classRoom)
                        .member(memberRepository.findByEmail("student@edumeet.test").orElseThrow())
                        .build());
    }

    @Test
    @DisplayName("없는 강의의 파일을 내려받으면 404")
    void downloadUnknownMeetingTest() throws Exception {
        expect(
                send(ownerToken, get(FILE_BASE + "/download/" + UNKNOWN_ID)),
                HttpStatus.NOT_FOUND,
                "MEETING_NOT_FOUND");
    }

    @Test
    @DisplayName("없는 강의의 파일 정보를 조회하면 404")
    void infoUnknownMeetingTest() throws Exception {
        expect(
                send(ownerToken, get(FILE_BASE + "/info/" + UNKNOWN_ID)),
                HttpStatus.NOT_FOUND,
                "MEETING_NOT_FOUND");
    }

    @Test
    @DisplayName("없는 강의의 파일 존재 여부를 확인하면 404")
    void existsUnknownMeetingTest() throws Exception {
        expect(
                send(ownerToken, get(FILE_BASE + "/exists/" + UNKNOWN_ID)),
                HttpStatus.NOT_FOUND,
                "MEETING_NOT_FOUND");
    }

    @Test
    @DisplayName("반 밖의 회원은 강의 파일을 내려받거나 조회할 수 없다")
    void outsiderTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, null);

        for (String path : List.of("/download/", "/info/", "/exists/")) {
            expect(
                    send(outsiderToken, get(FILE_BASE + path + meetingId)),
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN");
        }
    }

    @Test
    @DisplayName("파일이 없는 강의에서 내려받으면 404")
    void downloadWithoutFileTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, null);

        expect(
                send(ownerToken, get(FILE_BASE + "/download/" + meetingId)),
                HttpStatus.NOT_FOUND,
                "MEETING_FILE_NOT_FOUND");
    }

    @Test
    @DisplayName("S3에 파일이 없으면 404")
    void downloadMissingObjectTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, "https://bucket.s3.test/summaries/summary.pdf");
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().build());

        expect(
                send(ownerToken, get(FILE_BASE + "/download/" + meetingId)),
                HttpStatus.NOT_FOUND,
                "MEETING_FILE_NOT_FOUND");
    }

    @Test
    @DisplayName("없는 반의 요약을 조회하면 404")
    void summaryUnknownClassTest() throws Exception {
        expect(
                send(ownerToken, get(SUMMARY_BASE + "/" + UNKNOWN_ID)),
                HttpStatus.NOT_FOUND,
                "CLASS_NOT_FOUND");
    }

    @Test
    @DisplayName("없는 반에 요약본을 올리면 404")
    void uploadUnknownClassTest() throws Exception {
        expect(
                upload(UNKNOWN_ID, UNKNOWN_ID, summary("summary.pdf", "application/pdf")),
                HttpStatus.NOT_FOUND,
                "CLASS_NOT_FOUND");
    }

    @Test
    @DisplayName("없는 강의에 요약본을 올리면 404")
    void uploadUnknownMeetingTest() throws Exception {
        expect(
                upload(classRoom.getId(), UNKNOWN_ID, summary("summary.pdf", "application/pdf")),
                HttpStatus.NOT_FOUND,
                "MEETING_NOT_FOUND");
    }

    @Test
    @DisplayName("다른 반의 강의에 요약본을 올리면 404")
    void uploadOtherClassMeetingTest() throws Exception {
        Long meetingId = saveMeeting(saveClass(), null);

        expect(
                upload(classRoom.getId(), meetingId, summary("summary.pdf", "application/pdf")),
                HttpStatus.NOT_FOUND,
                "MEETING_NOT_FOUND");
    }

    @Test
    @DisplayName("파일 없이 요약본을 올리면 400")
    void uploadWithoutFileTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, null);

        expect(
                sendWithKey(
                        serviceKey,
                        multipart(SUMMARY_BASE + "/" + classRoom.getId())
                                .param("class_id", classRoom.getId().toString())
                                .param("meeting_id", meetingId.toString())),
                HttpStatus.BAD_REQUEST,
                "SUMMARY_FILE_REQUIRED");
    }

    @Test
    @DisplayName("Markdown이나 PDF가 아닌 요약본을 올리면 400")
    void uploadUnsupportedTypeTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, null);

        expect(
                upload(classRoom.getId(), meetingId, summary("summary.png", "image/png")),
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_SUMMARY_TYPE");
    }

    @Test
    @DisplayName("서비스 키로 요약본을 올리면 201이고 강의에 연결된다")
    void uploadTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, null);

        upload(classRoom.getId(), meetingId, summary("summary.pdf", "application/pdf"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.meeting_id").value(meetingId.toString()));

        assertThat(meetingRepository.findById(meetingId).orElseThrow().getS3url()).endsWith(".pdf");
    }

    @Test
    @DisplayName("서비스 키가 없거나 틀리면 401, 사용자 토큰이면 방장도 403이고 강의는 그대로다")
    void uploadWithoutKeyTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, null);
        MockMultipartFile file = summary("summary.pdf", "application/pdf");

        expect(
                mockMvc.perform(uploadRequest(classRoom.getId(), meetingId, file)),
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED");
        for (String key : List.of("", "wrong", serviceKey + "x")) {
            expect(
                    sendWithKey(key, uploadRequest(classRoom.getId(), meetingId, file)),
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED");
        }
        for (String token : List.of(ownerToken, studentToken, outsiderToken)) {
            expect(
                    send(token, uploadRequest(classRoom.getId(), meetingId, file)),
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN");
        }

        assertThat(meetingRepository.findById(meetingId).orElseThrow().getS3url()).isNull();
    }

    @Test
    @DisplayName("서비스 키로 다른 API를 부르면 401")
    void keyOnOtherEndpointTest() throws Exception {
        for (String path :
                List.of(
                        SUMMARY_BASE + "/" + classRoom.getId(),
                        "/api/v1/meetingroom/" + classRoom.getId(),
                        "/api/v1/members/me")) {
            expect(sendWithKey(serviceKey, get(path)), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        }
    }

    @Test
    @DisplayName("서비스 키가 비어 있으면 필터를 만들 수 없다")
    void blankKeyTest() {
        for (String key : List.of("", " ")) {
            assertThatThrownBy(() -> new ServiceKeyAuthenticationFilter(key))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("강의 파일은 방장과 학생이 내려받는다")
    void downloadTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, "https://bucket.s3.test/summaries/summary.pdf");
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenAnswer(
                        invocation ->
                                new ResponseInputStream<>(
                                        GetObjectResponse.builder()
                                                .contentType("application/pdf")
                                                .contentLength(1L)
                                                .build(),
                                        new ByteArrayInputStream(new byte[] {1})));

        for (String token : List.of(ownerToken, studentToken)) {
            send(token, get(FILE_BASE + "/download/" + meetingId)).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("삭제된 반에는 요약본을 올리거나 강의 파일을 내려받을 수 없다")
    void deletedClassTest() throws Exception {
        Long meetingId = saveMeeting(classRoom, "https://bucket.s3.test/summaries/summary.pdf");
        classRoom.markAsDeleted();
        classRepository.saveAndFlush(classRoom);

        expect(
                upload(classRoom.getId(), meetingId, summary("summary.pdf", "application/pdf")),
                HttpStatus.NOT_FOUND,
                "CLASS_NOT_FOUND");
        expect(
                send(ownerToken, get(FILE_BASE + "/download/" + meetingId)),
                HttpStatus.NOT_FOUND,
                "CLASS_NOT_FOUND");
    }

    private void expect(ResultActions result, HttpStatus status, String code) throws Exception {
        result.andExpect(status().is(status.value())).andExpect(jsonPath("$.code").value(code));
    }

    private MockMultipartFile summary(String fileName, String contentType) {
        return new MockMultipartFile("summary_pdf", fileName, contentType, new byte[] {1});
    }

    private ResultActions upload(Long classId, Long meetingId, MockMultipartFile file)
            throws Exception {
        return sendWithKey(serviceKey, uploadRequest(classId, meetingId, file));
    }

    private MockHttpServletRequestBuilder uploadRequest(
            Long classId, Long meetingId, MockMultipartFile file) {
        return multipart(SUMMARY_BASE + "/" + classId)
                .file(file)
                .param("class_id", classId.toString())
                .param("meeting_id", meetingId.toString());
    }

    private ResultActions sendWithKey(String key, MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.header("X-Service-Key", key));
    }

    private ResultActions send(String token, MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, token));
    }

    private ClassRoom saveClass() {
        Member owner = memberRepository.findByEmail("owner@edumeet.test").orElseThrow();
        return classRepository.save(ClassRoom.builder().member(owner).title("자바 기초").build());
    }

    private Long saveMeeting(ClassRoom classRoom, String s3url) {
        return meetingRepository
                .save(
                        Meeting.builder()
                                .classRoom(classRoom)
                                .title("1교시")
                                .startTime(LocalDateTime.of(2026, 1, 5, 9, 0))
                                .s3url(s3url)
                                .build())
                .getId();
    }
}
