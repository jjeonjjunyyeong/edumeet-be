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
    private static final long MISSING_ID = Long.MAX_VALUE;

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
        jdbcTemplate.update("update member set nickname = '방장' where email = ?", OWNER_EMAIL);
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
    @DisplayName("게시글 생성 요청에 기존 id를 넣어도 새 글이 생기고 기존 글은 그대로다")
    void createBoardIgnoresIdTest() throws Exception {
        Long boardId = createBoard();

        Long createdId =
                readId(
                        send(
                                        post(boardBase),
                                        Map.of("id", boardId, "title", "새 글", "content", "새 내용"))
                                .andExpect(status().isCreated()),
                        "id");

        assertThat(createdId).isNotEqualTo(boardId);
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select title from board where id = ?", String.class, boardId))
                .isEqualTo("첫 글");
    }

    @Test
    @DisplayName("카테고리 생성 요청에 기존 id를 넣어도 새 카테고리가 생기고 기존 카테고리는 그대로다")
    void createCategoryIgnoresIdTest() throws Exception {
        Long categoryId = createCategory();

        Long createdId =
                readId(
                        send(post(categoryBase), Map.of("id", categoryId, "categoryName", "자료실"))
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

        send(put(boardBase + "/" + boardId), Map.of("title", "고친 글", "content", "고친 내용"))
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

    @Test
    @DisplayName("없는 게시글을 조회하거나 복원하면 404")
    void missingBoardTest() throws Exception {
        send(get(boardBase + "/" + MISSING_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
        send(patch(boardBase + "/" + MISSING_ID + "/restore"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
    }

    @Test
    @DisplayName("다른 클래스의 경로로 게시글을 조회하거나 삭제하면 404이고 글은 남는다")
    void boardOfOtherClassTest() throws Exception {
        Long boardId = createBoard();
        String otherBase = "/api/v1/class/" + createOtherClass() + "/boards";

        send(get(otherBase + "/" + boardId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
        send(delete(otherBase + "/" + boardId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));

        send(get(boardBase + "/" + boardId)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("삭제되지 않은 게시글을 복원하면 409")
    void restoreNotDeletedTest() throws Exception {
        Long boardId = createBoard();

        send(patch(boardBase + "/" + boardId + "/restore"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_DELETED"));
    }

    @Test
    @DisplayName("공지를 추천 게시글로 바꾸면 409")
    void noticeToRecommendedTest() throws Exception {
        Map<String, Object> notice = Map.of("title", "공지", "content", "내용", "boardType", "NOTICE");
        Long boardId = readId(send(post(boardBase), notice), "id");
        Map<String, Object> recommended = new HashMap<>(notice);
        recommended.put("boardType", "RECOMMENDED");

        send(put(boardBase + "/" + boardId), recommended)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_BOARD_TYPE_CHANGE"));
    }

    @Test
    @DisplayName("없는 카테고리를 조회하거나 그 카테고리에 글을 쓰면 404")
    void missingCategoryTest() throws Exception {
        send(get(categoryBase + "/" + MISSING_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
        send(post(boardBase), Map.of("title", "첫 글", "content", "내용", "categoryId", MISSING_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    @DisplayName("다른 클래스의 경로로 카테고리를 조회하면 404")
    void categoryOfOtherClassTest() throws Exception {
        Long categoryId = createCategory();
        String otherBase = "/api/classes/" + createOtherClass() + "/categories";

        send(get(otherBase + "/" + categoryId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    @DisplayName("카테고리를 자기 자신이나 하위 카테고리 아래로 옮기면 400")
    void moveUnderDescendantTest() throws Exception {
        Long parentId = createCategory();
        Long childId = createChildCategory(parentId);

        for (Long newParentId : List.of(parentId, childId)) {
            send(patch(categoryBase + "/" + parentId + "/move")
                            .param("newParentId", String.valueOf(newParentId)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CATEGORY_PARENT"));
        }
    }

    @Test
    @DisplayName("추천 기준값을 음수로 바꾸면 400이고 기준값은 그대로다")
    void negativeThresholdTest() throws Exception {
        Long categoryId = createCategory();
        int threshold = thresholdOf(categoryId);

        send(patch(categoryBase + "/" + categoryId + "/threshold").param("threshold", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(thresholdOf(categoryId)).isEqualTo(threshold);
    }

    @Test
    @DisplayName("하위 카테고리가 있는 카테고리를 삭제하면 409이고 카테고리는 남는다")
    void deleteCategoryWithChildrenTest() throws Exception {
        Long parentId = createCategory();
        createChildCategory(parentId);

        send(delete(categoryBase + "/" + parentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_HAS_CHILDREN"));

        send(get(categoryBase + "/" + parentId)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("게시글과 카테고리의 작성자는 이메일로 저장되고 응답에는 닉네임이 나온다")
    void writerNicknameTest() throws Exception {
        Long boardId = createBoard();
        Long categoryId = createCategory();
        createChildCategory(categoryId);

        assertThat(
                        jdbcTemplate.queryForObject(
                                "select writer from board where id = ?", String.class, boardId))
                .isEqualTo(OWNER_EMAIL);
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select created_by from board_category where id = ?",
                                String.class,
                                categoryId))
                .isEqualTo(OWNER_EMAIL);
        send(get(boardBase + "/" + boardId)).andExpect(jsonPath("$.writer").value("방장"));
        send(get(boardBase)).andExpect(jsonPath("$.dtoList[0].writer").value("방장"));
        send(get(categoryBase + "/" + categoryId)).andExpect(jsonPath("$.createdBy").value("방장"));
        for (String path : List.of("", "/roots", "/" + categoryId + "/subcategories")) {
            send(get(categoryBase + path)).andExpect(jsonPath("$[0].createdBy").value("방장"));
        }
    }

    @Test
    @DisplayName("게시글의 작성자 검색은 닉네임으로 찾고 이메일로는 찾지 않는다")
    void searchByWriterTest() throws Exception {
        createBoard();

        send(get(boardBase).param("type", "w").param("keyword", "방"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        send(get(boardBase).param("type", "w").param("keyword", OWNER_EMAIL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    @DisplayName("생성 요청의 조회수와 좋아요 수는 저장되지 않는다")
    void createIgnoresCountsTest() throws Exception {
        Long boardId =
                readId(
                        send(
                                post(boardBase),
                                Map.of(
                                        "title",
                                        "첫 글",
                                        "content",
                                        "내용",
                                        "view",
                                        9999,
                                        "favorite",
                                        9999)),
                        "id");

        send(get(boardBase + "/" + boardId))
                .andExpect(jsonPath("$.view").value(1))
                .andExpect(jsonPath("$.favorite").value(0));
    }

    @Test
    @DisplayName("컬럼보다 긴 값, 빈 이름, 음수 기준값, 모르는 게시글 타입은 400")
    void invalidRequestTest() throws Exception {
        for (Map<String, Object> body :
                List.<Map<String, Object>>of(
                        Map.of("title", "가".repeat(51), "content", "내용"),
                        Map.of("title", "첫 글", "content", "가".repeat(20001)),
                        Map.of("title", "첫 글", "content", "내용", "boardType", "UNKNOWN"))) {
            send(post(boardBase), body).andExpect(status().isBadRequest());
        }
        for (Map<String, Object> body :
                List.<Map<String, Object>>of(
                        Map.of("categoryName", " "),
                        Map.of("categoryName", "가".repeat(256)),
                        Map.of("categoryName", "공지", "description", "가".repeat(256)),
                        Map.of("categoryName", "공지", "recommendThreshold", -1))) {
            send(post(categoryBase), body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
    }

    @Test
    @DisplayName("길이 상한의 한글 내용이 저장된다")
    void maxContentTest() throws Exception {
        send(post(boardBase), Map.of("title", "가".repeat(50), "content", "가".repeat(20000)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("다른 클래스의 카테고리를 부모로 등록하거나 그 하위 목록을 조회하면 404")
    void parentOfOtherClassTest() throws Exception {
        Long categoryId = createCategory();
        String otherBase = "/api/classes/" + createOtherClass() + "/categories";

        send(post(otherBase), Map.of("categoryName", "하위", "parentId", categoryId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
        send(get(otherBase + "/" + categoryId + "/subcategories"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    @DisplayName("다른 클래스의 경로로 삭제된 게시글을 복원하면 404이고 글은 삭제된 채다")
    void restoreOfOtherClassTest() throws Exception {
        Long boardId = createBoard();
        send(delete(boardBase + "/" + boardId)).andExpect(status().isNoContent());

        send(patch("/api/v1/class/" + createOtherClass() + "/boards/" + boardId + "/restore"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));

        send(get(boardBase + "/" + boardId)).andExpect(status().isNotFound());
    }

    private Long createOtherClass() throws Exception {
        send(
                post("/api/v1/classroom"),
                Map.of("title", "다른 반", "description", "설명", "limit", 30, "tags", List.of()));
        Long ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        return classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).stream()
                .filter(classRoom -> classRoom.getTitle().equals("다른 반"))
                .findFirst()
                .orElseThrow()
                .getId();
    }

    private Long createChildCategory(Long parentId) throws Exception {
        return readId(
                send(
                        post(categoryBase),
                        Map.of("categoryName", "하위", "active", true, "parentId", parentId)),
                "id");
    }

    private Long createBoard() throws Exception {
        return readId(send(post(boardBase), Map.of("title", "첫 글", "content", "내용")), "id");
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
                                "boardImages",
                                List.of(Map.of("uuid", "u-1", "fileName", "a.png")))),
                "id");
    }

    private Long createCategory() throws Exception {
        Long categoryId =
                readId(
                        send(post(categoryBase), Map.of("categoryName", "공지", "active", true)),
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
