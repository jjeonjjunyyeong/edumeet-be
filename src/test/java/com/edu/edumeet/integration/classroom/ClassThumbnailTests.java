package com.edu.edumeet.integration.classroom;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import software.amazon.awssdk.services.s3.S3Client;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("클래스 썸네일 업로드 검증 테스트")
class ClassThumbnailTests {

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private S3Client s3Client;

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
    @DisplayName("이미지를 올리면 201이고 지우면 204, 다시 지우면 404")
    void uploadAndDeleteTest() throws Exception {
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", image);

        String body =
                upload("cover.png", image.toByteArray())
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String uuid = objectMapper.readTree(body).get("uuid").asText();

        remove(uuid).andExpect(status().isNoContent());
        remove(uuid)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("파일 없이 올리면 400")
    void withoutFileTest() throws Exception {
        mockMvc.perform(
                        multipart("/api/v1/classroom/thumbnail")
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("이미지가 아닌 파일을 올리면 400")
    void notImageTest() throws Exception {
        upload("notes.txt", new byte[10])
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));
    }

    @Test
    @DisplayName("5MB를 넘는 이미지를 올리면 413")
    void tooLargeTest() throws Exception {
        upload("cover.png", new byte[5 * 1024 * 1024 + 1])
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
    }

    private ResultActions upload(String fileName, byte[] content) throws Exception {
        return mockMvc.perform(
                multipart("/api/v1/classroom/thumbnail")
                        .file(new MockMultipartFile("files", fileName, null, content))
                        .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions remove(String uuid) throws Exception {
        return mockMvc.perform(
                delete("/api/v1/classroom/thumbnail/" + uuid)
                        .header(HttpHeaders.AUTHORIZATION, token));
    }
}
