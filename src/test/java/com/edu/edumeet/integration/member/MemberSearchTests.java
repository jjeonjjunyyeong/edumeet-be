package com.edu.edumeet.integration.member;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("회원 검색 테스트")
class MemberSearchTests {

    private static final String EMAIL = "search-target@edumeet.test";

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
        token = TestTokens.bearer(memberRepository, jwtService, EMAIL);
    }

    @Test
    @DisplayName("이메일 일부로 회원을 찾는다")
    void searchTest() throws Exception {
        search("SEARCH-TARGET", "0", "10")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value(EMAIL));
    }

    @Test
    @DisplayName("검색어가 공백을 빼고 2자보다 짧으면 400이다")
    void shortKeywordTest() throws Exception {
        search(" a ", "0", "10")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("KEYWORD_TOO_SHORT"));
        search(" ", "0", "10")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("KEYWORD_TOO_SHORT"));
    }

    @Test
    @DisplayName("page나 size가 범위를 벗어나면 400이다")
    void invalidPageTest() throws Exception {
        search("search", "-1", "10")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        search("search", "0", "101")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("검색어 하나로 볼 수 있는 회원은 모든 페이지를 합쳐 20명이다")
    void searchLimitTest() throws Exception {
        for (int i = 0; i < 25; i++) {
            TestTokens.bearer(memberRepository, jwtService, "many" + i + "@edumeet.test");
        }

        search("many", "0", "100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20));
        search("many", "1", "15")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
        search("many", "2", "10")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("page가 아주 커도 빈 목록이다")
    void largePageTest() throws Exception {
        search("search", "21474837", "100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private ResultActions search(String keyword, String page, String size) throws Exception {
        return mockMvc.perform(
                get("/api/v1/members/search")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .param("keyword", keyword)
                        .param("page", page)
                        .param("size", size));
    }
}
