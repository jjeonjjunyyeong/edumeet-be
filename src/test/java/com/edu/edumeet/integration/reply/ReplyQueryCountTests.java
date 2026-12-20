package com.edu.edumeet.integration.reply;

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
@DisplayName("댓글 쿼리 수 테스트")
class ReplyQueryCountTests {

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
    private String boardBase;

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
    }

    @Test
    @Disabled("#71 최상위 댓글마다 자식 댓글을 따로 조회한다")
    @DisplayName("계층 댓글 조회의 쿼리 수는 최상위 댓글 수와 무관하다")
    void hierarchicalTest() throws Exception {
        Long fewId = boardWithReplies(2);
        Long manyId = boardWithReplies(5);

        assertThat(hierarchicalQueries(manyId)).isEqualTo(hierarchicalQueries(fewId));
    }

    private Long boardWithReplies(int topLevelCount) throws Exception {
        Long boardId =
                readId(
                        send(
                                post(boardBase),
                                Map.of("title", "첫 글", "content", "내용", "writer", OWNER_EMAIL)),
                        "id");
        String replyBase = boardBase + "/" + boardId + "/replies";
        for (int i = 0; i < topLevelCount; i++) {
            Long parentId =
                    readId(
                            send(
                                    post(replyBase),
                                    Map.of(
                                            "boardId",
                                            boardId,
                                            "replyText",
                                            "댓글",
                                            "replayer",
                                            OWNER_EMAIL)),
                            "reply_id");
            send(
                    post(replyBase),
                    Map.of(
                            "boardId",
                            boardId,
                            "replyText",
                            "대댓글",
                            "replayer",
                            OWNER_EMAIL,
                            "parentReplyId",
                            parentId));
        }
        return boardId;
    }

    private long hierarchicalQueries(Long boardId) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return new QueryCounter(entityManagerFactory)
                .count(
                        () ->
                                mockMvc.perform(
                                                get(boardBase
                                                                + "/"
                                                                + boardId
                                                                + "/replies/hierarchical")
                                                        .param("page", "1")
                                                        .param("size", "10")
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                ownerToken))
                                        .andExpect(status().isOk()));
    }

    private Long readId(ResultActions result, String field) throws Exception {
        return objectMapper
                .readTree(result.andReturn().getResponse().getContentAsString())
                .get(field)
                .asLong();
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
}
