package com.edu.edumeet.integration.classroom;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("클래스 썸네일 업로드 검증 테스트")
class ClassThumbnailTests {

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;

    private String token;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        token = TestTokens.bearer(memberRepository, jwtService, "owner@edumeet.test");
    }

    @Test
    @DisplayName("이미지가 아닌 파일을 올리면 400")
    void notImageTest() throws Exception {
        upload("notes.txt", 10)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));
    }

    @Test
    @DisplayName("5MB를 넘는 이미지를 올리면 413")
    void tooLargeTest() throws Exception {
        upload("cover.png", 5 * 1024 * 1024 + 1)
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
    }

    private ResultActions upload(String fileName, int size) throws Exception {
        return mockMvc.perform(
                multipart("/api/v1/classroom/thumbnail")
                        .file(new MockMultipartFile("files", fileName, null, new byte[size]))
                        .header(HttpHeaders.AUTHORIZATION, token));
    }
}
