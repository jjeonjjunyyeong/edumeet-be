package com.edu.edumeet.integration.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.email.application.AuthCodeService;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.repository.MemberRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("이메일 인증과 가입 테스트")
class EmailVerificationTests {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    private static final String CODE = "AbCd1234";
    private static final String PASSWORD = "password1234";

    @MockitoBean private JavaMailSender javaMailSender;

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private AuthCodeService authCodeService;

    @Autowired private RedisTemplate<String, String> redisTemplate;

    @Autowired private MemberRepository memberRepository;

    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private String email;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        when(javaMailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        email = "user-" + UUID.randomUUID() + "@edumeet.test";
    }

    @Test
    @DisplayName("인증 코드를 요청하면 메일을 보내고 8자리 코드를 3분 만료로 저장한다")
    void sendCodeTest() throws Exception {
        mockMvc.perform(
                        post("/api/v1/members/send-code")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("email", email))))
                .andExpect(status().isOk());

        String key = "authcode:" + email;
        await().atMost(Duration.ofSeconds(10)).until(() -> redisTemplate.hasKey(key));
        assertThat(redisTemplate.opsForValue().get(key)).matches("[A-Za-z0-9]{8}");
        assertThat(redisTemplate.getExpire(key)).isBetween(1L, 180L);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender, timeout(10_000)).send(sent.capture());
        assertThat(sent.getValue().getRecipients(Message.RecipientType.TO))
                .extracting(Object::toString)
                .containsExactly(email);
    }

    @Test
    @DisplayName("저장된 코드와 같으면 인증에 성공한다")
    void verifyCodeTest() throws Exception {
        authCodeService.saveAuthCode(email, CODE);

        verifyCode(CODE).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("인증 성공"));
    }

    @Test
    @DisplayName("틀린 코드는 인증되지 않고, 그 뒤에도 맞는 코드로 인증할 수 있다")
    void verifyWrongCodeTest() throws Exception {
        authCodeService.saveAuthCode(email, CODE);

        String body = verifyCode("zzzz9999").andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("인증 성공");

        verifyCode(CODE).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("인증 성공"));
    }

    @Test
    @Disabled("#35 검증 횟수를 세지 않아 몇 번이든 시도할 수 있다")
    @DisplayName("코드 하나에 검증을 5회 넘게 시도하면 429다")
    void verifyAttemptLimitTest() throws Exception {
        authCodeService.saveAuthCode(email, CODE);
        for (int i = 0; i < 5; i++) {
            verifyCode("zzzz999" + i);
        }

        verifyCode(CODE).andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("인증한 주소로 가입하면 201이고 비밀번호를 암호화해 저장한다")
    void signupAfterVerificationTest() throws Exception {
        authCodeService.saveAuthCode(email, CODE);
        verifyCode(CODE).andExpect(status().isOk());

        signup().andExpect(status().isCreated());

        assertThat(memberRepository.findByEmail(email))
                .get()
                .satisfies(
                        member -> {
                            assertThat(member.getNickname()).isEqualTo("tester");
                            assertThat(member.getPassword()).isNotEqualTo(PASSWORD);
                            assertThat(passwordEncoder.matches(PASSWORD, member.getPassword()))
                                    .isTrue();
                        });
    }

    @Test
    @Disabled("#34 가입이 이메일 인증 여부를 확인하지 않는다")
    @DisplayName("인증하지 않은 주소로 가입하면 400이고 회원을 만들지 않는다")
    void signupWithoutVerificationTest() throws Exception {
        signup().andExpect(status().isBadRequest());

        assertThat(memberRepository.existsByEmail(email)).isFalse();
    }

    @Test
    @DisplayName("이미 가입한 주소로 다시 가입하면 409이고 회원을 더 만들지 않는다")
    void signupDuplicateEmailTest() throws Exception {
        authCodeService.saveAuthCode(email, CODE);
        verifyCode(CODE).andExpect(status().isOk());
        signup().andExpect(status().isCreated());
        Long memberId = memberRepository.findByEmail(email).map(Member::getId).orElseThrow();

        authCodeService.saveAuthCode(email, CODE);
        verifyCode(CODE).andExpect(status().isOk());
        signup().andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));

        assertThat(memberRepository.findByEmailContainingIgnoreCase(email))
                .extracting(Member::getId)
                .containsExactly(memberId);
    }

    @Test
    @DisplayName("이미 가입한 주소를 확인하면 409다")
    void emailCheckDuplicateTest() throws Exception {
        signup().andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/v1/members/email-check")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("email", email))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    private ResultActions verifyCode(String code) throws Exception {
        return mockMvc.perform(
                post("/api/v1/members/verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "code", code))));
    }

    private ResultActions signup() throws Exception {
        return mockMvc.perform(
                post("/api/v1/members/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json(
                                        Map.of(
                                                "email",
                                                email,
                                                "password",
                                                PASSWORD,
                                                "nickname",
                                                "tester"))));
    }

    private String json(Map<String, String> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
