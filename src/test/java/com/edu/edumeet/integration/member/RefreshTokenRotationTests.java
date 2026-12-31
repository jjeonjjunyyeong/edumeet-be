package com.edu.edumeet.integration.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.member.repository.RefreshTokenRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("refresh 토큰 회전 테스트")
class RefreshTokenRotationTests {

    private static final String EMAIL = "rotation@edumeet.test";
    private static final String PASSWORD = "password1234";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private Member member;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        member = memberRepository.save(Member.create(EMAIL, PASSWORD, "tester", passwordEncoder));
    }

    @AfterEach
    void tearDown() {
        refreshTokenRepository
                .findByMemberId(member.getId())
                .ifPresent(refreshTokenRepository::delete);
        memberRepository.delete(member);
    }

    @Test
    @DisplayName("재발급하면 refresh 토큰이 바뀌고 새 토큰으로 다시 재발급된다")
    void rotateTest() throws Exception {
        String first = login();

        MockHttpServletResponse response = refresh(first);
        assertThat(response.getStatus()).isEqualTo(200);
        String second = refreshToken(response);

        assertThat(second).isNotEqualTo(first);
        assertThat(refresh(second).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("회전된 옛 토큰을 다시 쓰면 401이고 새 토큰도 무효가 된다")
    void reuseTest() throws Exception {
        String first = login();
        String second = refreshToken(refresh(first));

        assertInvalid(refresh(first));
        assertInvalid(refresh(second));
    }

    @Test
    @DisplayName("같은 refresh 토큰으로 동시에 두 번 재발급하면 하나만 성공한다")
    void concurrentRefreshTest() throws Exception {
        String token = login();
        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<Integer> request =
                () -> {
                    barrier.await();
                    return refresh(token).getStatus();
                };

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> results = executor.invokeAll(List.of(request, request));

            assertThat(List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder(200, 401);
        } finally {
            executor.shutdown();
        }
    }

    @Test
    @DisplayName("나중에 로그인하면 먼저 로그인한 기기의 재발급은 401이고 나중 로그인은 유지된다")
    void anotherDeviceTest() throws Exception {
        String firstDevice = login();
        String secondDevice = login();

        assertInvalid(refresh(firstDevice));
        assertThat(refresh(secondDevice).getStatus()).isEqualTo(200);
    }

    private String login() throws Exception {
        return refreshToken(
                send("/api/v1/members/login", Map.of("email", EMAIL, "password", PASSWORD)));
    }

    private MockHttpServletResponse refresh(String refreshToken) throws Exception {
        return send("/api/v1/members/refresh", Map.of("refreshToken", refreshToken));
    }

    private MockHttpServletResponse send(String url, Map<String, String> body) throws Exception {
        return mockMvc.perform(
                        post(url)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andReturn()
                .getResponse();
    }

    private String refreshToken(MockHttpServletResponse response) throws Exception {
        return objectMapper.readTree(response.getContentAsString()).get("refreshToken").asText();
    }

    private void assertInvalid(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(objectMapper.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("INVALID_REFRESH_TOKEN");
    }
}
