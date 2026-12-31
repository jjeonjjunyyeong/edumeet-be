package com.edu.edumeet.integration.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
@DisplayName("댓글 결함 재현 테스트")
class ReplyTests {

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
    private Long boardId;
    private String replyBase;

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
        boardId =
                readLong(
                        send(
                                post(boardBase),
                                Map.of("title", "첫 글", "content", "내용", "writer", OWNER_EMAIL)),
                        "id");
        replyBase = boardBase + "/" + boardId + "/replies";
    }

    @Test
    @DisplayName("댓글을 등록하면 조회된다")
    void createAndReadTest() throws Exception {
        Long replyId = createReply();

        send(get(replyBase + "/" + replyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyText").value("첫 댓글"))
                .andExpect(jsonPath("$.boardId").value(boardId));
    }

    @Test
    @Disabled("#47 생성 요청 본문의 id로 기존 댓글을 덮어쓴다")
    @DisplayName("댓글 생성 요청에 기존 id를 넣어도 새 댓글이 생기고 기존 댓글은 그대로다")
    void createIgnoresIdTest() throws Exception {
        Long replyId = createReply();

        Long createdId =
                readLong(
                        send(
                                        post(replyBase),
                                        Map.of(
                                                "id",
                                                replyId,
                                                "boardId",
                                                boardId,
                                                "replyText",
                                                "새 댓글",
                                                "replayer",
                                                OWNER_EMAIL))
                                .andExpect(status().isOk()),
                        "reply_id");

        assertThat(createdId).isNotEqualTo(replyId);
        assertThat(
                        jdbcTemplate.queryForObject(
                                "select reply_text from reply where id = ?", String.class, replyId))
                .isEqualTo("첫 댓글");
    }

    @Test
    @DisplayName("없는 댓글을 조회하면 404")
    void readMissingTest() throws Exception {
        send(get(replyBase + "/" + MISSING_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 댓글을 수정하면 404")
    void modifyMissingTest() throws Exception {
        send(
                        put(replyBase + "/" + MISSING_ID),
                        Map.of("boardId", boardId, "replyText", "고친 댓글", "replayer", OWNER_EMAIL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 댓글을 삭제하면 404")
    void removeMissingTest() throws Exception {
        send(delete(replyBase + "/" + MISSING_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 댓글의 대댓글을 조회하면 404")
    void childrenOfMissingTest() throws Exception {
        send(get(replyBase + "/" + MISSING_ID + "/children"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 게시글에 댓글을 달면 404")
    void createOnMissingBoardTest() throws Exception {
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                        post(boardBase + "/" + MISSING_ID + "/replies")
                                .header(HttpHeaders.AUTHORIZATION, ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "boardId",
                                                        MISSING_ID,
                                                        "replyText",
                                                        "댓글",
                                                        "replayer",
                                                        OWNER_EMAIL))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
    }

    @Test
    @DisplayName("삭제된 게시글에 댓글을 달면 404")
    void createOnDeletedBoardTest() throws Exception {
        send(delete(boardBase + "/" + boardId));

        send(
                        post(replyBase),
                        Map.of("boardId", boardId, "replyText", "댓글", "replayer", OWNER_EMAIL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 댓글에 대댓글을 달면 404")
    void createChildOfMissingTest() throws Exception {
        createChild(MISSING_ID)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"));
    }

    @Test
    @DisplayName("대댓글에 댓글을 달면 400")
    void createGrandchildTest() throws Exception {
        Long childId = readLong(createChild(createReply()), "reply_id");

        createChild(childId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REPLY_DEPTH_EXCEEDED"));
    }

    private ResultActions createChild(Long parentId) throws Exception {
        return send(
                post(replyBase + "/" + parentId + "/reply"),
                Map.of("boardId", boardId, "replyText", "대댓글", "replayer", OWNER_EMAIL));
    }

    private Long createReply() throws Exception {
        return readLong(
                send(
                        post(replyBase),
                        Map.of("boardId", boardId, "replyText", "첫 댓글", "replayer", OWNER_EMAIL)),
                "reply_id");
    }

    private Long readLong(ResultActions result, String field) throws Exception {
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
