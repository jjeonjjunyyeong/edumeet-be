package com.edu.edumeet.integration.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
        boardId = readLong(send(post(boardBase), Map.of("title", "첫 글", "content", "내용")), "id");
        replyBase = boardBase + "/" + boardId + "/replies";
    }

    @Test
    @DisplayName("댓글을 등록하면 조회된다")
    void createAndReadTest() throws Exception {
        Long replyId = createReply();

        send(get(replyBase + "/" + replyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyText").value("첫 댓글"))
                .andExpect(jsonPath("$.boardId").value(boardId))
                .andExpect(jsonPath("$.writer").value("방장"))
                .andExpect(jsonPath("$.replayer").doesNotExist());
    }

    @Test
    @DisplayName("댓글 생성 요청에 기존 id를 넣어도 새 댓글이 생기고 기존 댓글은 그대로다")
    void createIgnoresIdTest() throws Exception {
        Long replyId = createReply();

        Long createdId =
                readLong(
                        send(post(replyBase), Map.of("id", replyId, "replyText", "새 댓글"))
                                .andExpect(status().isCreated()),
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
        send(put(replyBase + "/" + MISSING_ID), Map.of("replyText", "고친 댓글"))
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
                                        objectMapper.writeValueAsString(Map.of("replyText", "댓글"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
    }

    @Test
    @DisplayName("삭제된 게시글에 댓글을 달면 404")
    void createOnDeletedBoardTest() throws Exception {
        send(delete(boardBase + "/" + boardId));

        send(post(replyBase), Map.of("replyText", "댓글"))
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

    @Test
    @DisplayName("댓글 목록과 대댓글에 작성자의 닉네임이 나온다")
    void listWriterTest() throws Exception {
        Long parentId = createReply();
        createChild(parentId).andExpect(status().isCreated());

        send(get(replyBase))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dtoList[*].writer").value(contains("방장", "방장")));
        send(get(replyBase + "/hierarchical"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dtoList[0].writer").value("방장"))
                .andExpect(jsonPath("$.dtoList[0].children[0].writer").value("방장"));
        send(get(replyBase + "/" + parentId + "/children"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].writer").value("방장"));
    }

    @Test
    @DisplayName("다른 클래스의 경로나 없는 게시글로는 댓글을 읽거나 쓸 수 없다")
    void otherClassPathTest() throws Exception {
        Long replyId = createReply();
        send(
                post("/api/v1/classroom"),
                Map.of("title", "다른 반", "description", "설명", "limit", 30, "tags", List.of()));
        Long ownerId = memberRepository.findByEmail(OWNER_EMAIL).orElseThrow().getId();
        Long otherClassId =
                classRepository.findAllByMemberIdAndIsDeletedFalse(ownerId).stream()
                        .filter(classRoom -> classRoom.getTitle().equals("다른 반"))
                        .findFirst()
                        .orElseThrow()
                        .getId();

        for (String base :
                List.of(
                        "/api/v1/class/" + otherClassId + "/boards/" + boardId + "/replies",
                        boardBase + "/" + MISSING_ID + "/replies")) {
            Map<String, String> body = Map.of("replyText", "댓글");
            for (ResultActions result :
                    List.of(
                            send(get(base)),
                            send(get(base + "/hierarchical")),
                            send(get(base + "/" + replyId)),
                            send(get(base + "/" + replyId + "/children")),
                            send(post(base), body),
                            send(post(base + "/" + replyId + "/reply"), body),
                            send(put(base + "/" + replyId), body),
                            send(delete(base + "/" + replyId)))) {
                result.andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.code").value("BOARD_NOT_FOUND"));
            }
        }
    }

    private ResultActions createChild(Long parentId) throws Exception {
        return send(post(replyBase + "/" + parentId + "/reply"), Map.of("replyText", "대댓글"));
    }

    private Long createReply() throws Exception {
        return readLong(send(post(replyBase), Map.of("replyText", "첫 댓글")), "reply_id");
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
