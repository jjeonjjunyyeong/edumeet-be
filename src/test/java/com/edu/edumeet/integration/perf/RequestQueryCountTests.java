package com.edu.edumeet.integration.perf;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.support.QueryCounter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

// 측정 도구라 단언하지 않는다. perf/restore.sh로 띄운 시드 DB에 ./gradlew queryCount로 실행한다
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Tag("query-count")
@DisplayName("요청당 쿼리 수 기록")
class RequestQueryCountTests {

    private static final String BOARDS = "/api/v1/class/1/boards";
    private static final String STUDENT_EMAIL = "student001@perf.edumeet.local";

    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired private JwtService jwtService;

    @Autowired private EntityManager entityManager;

    @Autowired private EntityManagerFactory entityManagerFactory;

    private MockMvc mockMvc;

    private String ownerToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.webAppContextSetup(webApplicationContext)
                        .apply(springSecurity())
                        .build();
        ownerToken = "Bearer " + jwtService.generateAccessToken(1L, "owner01@perf.edumeet.local");
        studentToken = "Bearer " + jwtService.generateAccessToken(21L, STUDENT_EMAIL);
    }

    @Test
    @DisplayName("시나리오 1~6의 요청을 한 번씩 보내 쿼리 수를 출력한다")
    void recordTest() throws Exception {
        record("1a", ownerToken, BOARDS + "/1");
        record("1b", ownerToken, BOARDS + "/51");
        record("2a", ownerToken, BOARDS + "?page=1&size=10");
        record("2b", ownerToken, BOARDS + "?page=500&size=10");
        record("2c", ownerToken, BOARDS + "?page=1&size=10&type=tc&keyword=후기");
        record("3", ownerToken, BOARDS + "/1/replies/hierarchical?page=1&size=10");
        record("4a", ownerToken, "/api/v1/class/1/assignments");
        record("4b", ownerToken, "/api/v1/class/1/assignments/1");
        record(
                "4c",
                studentToken,
                "/api/v1/class/1/submissions/student/" + STUDENT_EMAIL + "/assignments");
        record("5", ownerToken, "/api/v1/members/me");
        record("6", ownerToken, "/api/v1/members/search?keyword=ki");
    }

    private void record(String scenario, String token, String url) throws Exception {
        entityManager.flush();
        entityManager.clear();
        long queries =
                new QueryCounter(entityManagerFactory)
                        .count(
                                () -> {
                                    mockMvc.perform(
                                                    get(url).header(
                                                                    HttpHeaders.AUTHORIZATION,
                                                                    token))
                                            .andExpect(status().isOk());
                                    // 테스트 트랜잭션은 커밋하지 않으므로, 실제 요청이 커밋할 때 보내는 쓰기 쿼리를 여기서 내보낸다
                                    entityManager.flush();
                                });
        System.out.printf("%-3s %3d  GET %s%n", scenario, queries, url);
    }
}
