package com.edu.edumeet.integration.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.jdbc.core.JdbcTemplate;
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
@DisplayName("게시글·카테고리 결함 재현 테스트")
class BoardTests {

    private static final String OWNER_EMAIL = "owner@edumeet.test";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private MemberRepository memberRepository;

    @Autowired private JwtService jwtService;

    @Autowired private ClassRepository classRepository;

    @Autowired private EntityManager entityManager;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private String ownerToken;
    private String boardBase;
    private String categoryBase;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = TestTokens.bearer(memberRepository, jwtService, OWNER_EMAIL);
        Long ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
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
        Long classId = classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).get(0).getId();
        boardBase = "/api/v1/class/" + classId + "/boards";
        categoryBase = "/api/classes/" + classId + "/categories";
    }

    @Test
    @DisplayName("게시글을 조회하면 조회수가 1 오르고 첨부가 응답에 나온다")
    void readTest() throws Exception {
        Long boardId = createBoardWithAttachment();

        send(get(boardBase + "/" + boardId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.view").value(1))
                .andExpect(jsonPath("$.boardImages.length()").value(1))
                .andExpect(jsonPath("$.boardImages[0].fileName").value("a.png"));

        assertThat(viewOf(boardId)).isEqualTo(1);
    }

    @Test
    @DisplayName("카테고리 추천 기준값을 바꾸면 저장된다")
    void thresholdTest() throws Exception {
        Long categoryId = createCategory();

        send(patch(categoryBase + "/" + categoryId + "/threshold").param("threshold", "3"))
                .andExpect(status().isOk());

        assertThat(thresholdOf(categoryId)).isEqualTo(3);
    }

    @Test
    @Disabled("#47 생성 요청 본문의 id로 기존 게시글을 덮어쓴다")
    @DisplayName("게시글 생성 요청에 기존 id를 넣어도 새 글이 생기고 기존 글은 그대로다")
    void createBoardIgnoresIdTest() throws Exception {
        Long boardId = createBoard();

        Long createdId =
                readId(
                        send(
                                        post(boardBase),
                                        Map.of(
                                                "id",
                                                boardId,
                                                "title",
                                                "새 글",
                                                "content",
                                                "새 내용",
                                                "writer",
                                                OWNER_EMAIL))
                                .andExpect(status().isCreated()),
                        "id");

        assertThat(createdId).isNotEqualTo(boardId);
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select title from board where id = ?", String.class, boardId))
                .isEqualTo("첫 글");
    }

    @Test
    @Disabled("#47 생성 요청 본문의 id로 기존 카테고리를 덮어쓴다")
    @DisplayName("카테고리 생성 요청에 기존 id를 넣어도 새 카테고리가 생기고 기존 카테고리는 그대로다")
    void createCategoryIgnoresIdTest() throws Exception {
        Long categoryId = createCategory();

        Long createdId =
                readId(
                        send(
                                        post(categoryBase),
                                        Map.of(
                                                "id",
                                                categoryId,
                                                "categoryName",
                                                "자료실",
                                                "createdBy",
                                                OWNER_EMAIL))
                                .andExpect(status().isCreated()),
                        "id");

        assertThat(createdId).isNotEqualTo(categoryId);
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select category_name from board_category where id = ?",
                                String.class,
                                categoryId))
                .isEqualTo("공지");
    }

    @Test
    @Disabled("#48 게시글을 조회할 때마다 첨부 행을 지우고 다시 만든다")
    @DisplayName("게시글을 조회해도 첨부 행은 그대로다")
    void readKeepsAttachmentTest() throws Exception {
        Long boardId = createBoardWithAttachment();
        List<Long> before = attachmentIdsOf(boardId);

        send(get(boardBase + "/" + boardId)).andExpect(status().isOk());

        assertThat(attachmentIdsOf(boardId)).isEqualTo(before);
    }

    @Test
    @Disabled("#49 게시글 수정이 조회수를 올린다")
    @DisplayName("게시글을 수정해도 조회수는 그대로다")
    void modifyKeepsViewTest() throws Exception {
        Long boardId = createBoard();

        send(
                        put(boardBase + "/" + boardId),
                        Map.of("title", "고친 글", "content", "고친 내용", "writer", OWNER_EMAIL))
                .andExpect(status().isOk());

        assertThat(viewOf(boardId)).isZero();
    }

    @Test
    @Disabled("#49 게시글 삭제가 조회수를 올린다")
    @DisplayName("게시글을 삭제해도 조회수는 그대로다")
    void removeKeepsViewTest() throws Exception {
        Long boardId = createBoard();

        send(delete(boardBase + "/" + boardId)).andExpect(status().isNoContent());

        assertThat(viewOf(boardId)).isZero();
    }

    @Test
    @Disabled("#49 게시글 좋아요가 조회수를 올린다")
    @DisplayName("게시글에 좋아요를 눌러도 조회수는 그대로다")
    void favoriteKeepsViewTest() throws Exception {
        Long boardId = createBoard();

        send(post(boardBase + "/" + boardId + "/favorite")).andExpect(status().isOk());

        assertThat(viewOf(boardId)).isZero();
    }

    @Test
    @Disabled("#49 게시글 싫어요가 조회수를 올린다")
    @DisplayName("게시글에 싫어요를 눌러도 조회수는 그대로다")
    void dislikeKeepsViewTest() throws Exception {
        Long boardId = createBoard();

        send(post(boardBase + "/" + boardId + "/dislike")).andExpect(status().isOk());

        assertThat(viewOf(boardId)).isZero();
    }

    @Test
    @Disabled("#50 카테고리를 이동하면 추천 기준값이 10으로 돌아간다")
    @DisplayName("카테고리를 이동해도 추천 기준값은 그대로다")
    void moveKeepsThresholdTest() throws Exception {
        Long categoryId = createCategory();
        send(patch(categoryBase + "/" + categoryId + "/threshold").param("threshold", "3"));

        send(patch(categoryBase + "/" + categoryId + "/move")).andExpect(status().isOk());

        assertThat(thresholdOf(categoryId)).isEqualTo(3);
    }

    @Test
    @Disabled("#50 카테고리를 비활성화하면 추천 기준값이 10으로 돌아간다")
    @DisplayName("카테고리를 비활성화해도 추천 기준값은 그대로다")
    void deactivateKeepsThresholdTest() throws Exception {
        Long categoryId = createCategory();
        send(patch(categoryBase + "/" + categoryId + "/threshold").param("threshold", "3"));

        send(patch(categoryBase + "/" + categoryId + "/active").param("isActive", "false"))
                .andExpect(status().isOk());

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select is_active from board_category where id = ?",
                                Boolean.class,
                                categoryId))
                .isFalse();
        assertThat(thresholdOf(categoryId)).isEqualTo(3);
    }

    private Long createBoard() throws Exception {
        return readId(
                send(
                        post(boardBase),
                        Map.of("title", "첫 글", "content", "내용", "writer", OWNER_EMAIL)),
                "id");
    }

    private Long createBoardWithAttachment() throws Exception {
        return readId(
                send(
                        post(boardBase),
                        Map.of(
                                "title",
                                "첫 글",
                                "content",
                                "내용",
                                "writer",
                                OWNER_EMAIL,
                                "boardImages",
                                List.of(Map.of("uuid", "u-1", "fileName", "a.png")))),
                "id");
    }

    private Long createCategory() throws Exception {
        Long categoryId =
                readId(
                        send(
                                post(categoryBase),
                                Map.of(
                                        "categoryName",
                                        "공지",
                                        "createdBy",
                                        OWNER_EMAIL,
                                        "active",
                                        true)),
                        "id");
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select is_active from board_category where id = ?",
                                Boolean.class,
                                categoryId))
                .isTrue();
        return categoryId;
    }

    private long viewOf(Long boardId) {
        return jdbcTemplate.queryForObject(
                "select view from board where id = ?", Long.class, boardId);
    }

    private int thresholdOf(Long categoryId) {
        return jdbcTemplate.queryForObject(
                "select recommend_threshold from board_category where id = ?",
                Integer.class,
                categoryId);
    }

    private List<Long> attachmentIdsOf(Long boardId) {
        return jdbcTemplate.queryForList(
                "select id from board_file_upload where board_id = ? order by id",
                Long.class,
                boardId);
    }

    private Long readId(ResultActions result, String field) throws Exception {
        return objectMapper
                .readTree(result.andReturn().getResponse().getContentAsString())
                .get(field)
                .asLong();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return send(
                request.contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result =
                mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, ownerToken));
        entityManager.flush();
        entityManager.clear();
        return result;
    }
}
