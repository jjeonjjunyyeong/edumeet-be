package com.edu.edumeet.integration.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.repository.MemberRepository;
import com.edu.edumeet.support.QueryCounter;
import com.edu.edumeet.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.HashMap;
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
@DisplayName("카테고리 쿼리 수 테스트")
class CategoryQueryCountTests {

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
    private CategoryTree few;
    private CategoryTree many;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        few = categoryTree(2);
        many = categoryTree(5);
    }

    @Test
    @Disabled("#72 하위 카테고리마다 children을 지연 로딩한다")
    @DisplayName("카테고리 목록 조회의 쿼리 수는 하위 카테고리 수와 무관하다")
    void listTest() throws Exception {
        assertThat(queries(many.base())).isEqualTo(queries(few.base()));
    }

    @Test
    @Disabled("#72 하위 카테고리마다 children을 지연 로딩한다")
    @DisplayName("루트 카테고리 조회의 쿼리 수는 하위 카테고리 수와 무관하다")
    void rootsTest() throws Exception {
        assertThat(queries(many.base() + "/roots")).isEqualTo(queries(few.base() + "/roots"));
    }

    @Test
    @Disabled("#72 하위 카테고리마다 children을 지연 로딩한다")
    @DisplayName("하위 카테고리 조회의 쿼리 수는 하위 카테고리 수와 무관하다")
    void subcategoriesTest() throws Exception {
        assertThat(queries(many.subcategories())).isEqualTo(queries(few.subcategories()));
    }

    private CategoryTree categoryTree(int childCount) throws Exception {
        send(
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
        String base = "/api/classes/" + classId + "/categories";
        Long rootId = createCategory(base, "게시판", null);
        for (int i = 0; i < childCount; i++) {
            Long childId = createCategory(base, "하위" + i, rootId);
            createCategory(base, "하위" + i + "-1", childId);
        }
        return new CategoryTree(base, rootId);
    }

    private Long createCategory(String base, String name, Long parentId) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("categoryName", name);
        body.put("createdBy", OWNER_EMAIL);
        body.put("active", true);
        body.put("parentId", parentId);
        return objectMapper
                .readTree(send(post(base), body).andReturn().getResponse().getContentAsString())
                .get("id")
                .asLong();
    }

    private long queries(String url) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return new QueryCounter(entityManagerFactory)
                .count(
                        () ->
                                mockMvc.perform(
                                                get(url).header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                ownerToken))
                                        .andExpect(status().isOk()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result =
                mockMvc.perform(
                        request.header(HttpHeaders.AUTHORIZATION, ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)));
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private record CategoryTree(String base, Long rootId) {

        String subcategories() {
            return base + "/" + rootId + "/subcategories";
        }
    }
}
