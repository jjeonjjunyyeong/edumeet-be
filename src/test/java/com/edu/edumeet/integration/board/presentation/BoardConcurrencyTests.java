package com.edu.edumeet.integration.board.presentation;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.edumeet.board.domain.BoardType;
import com.edu.edumeet.board.infrastructure.BoardCategoryJpaEntity;
import com.edu.edumeet.board.infrastructure.BoardCategoryJpaRepository;
import com.edu.edumeet.board.infrastructure.BoardJpaEntity;
import com.edu.edumeet.board.infrastructure.BoardJpaRepository;
import com.edu.edumeet.board.presentation.BoardService;
import com.edu.edumeet.board.presentation.dto.BoardDTO;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("게시글 동시성 테스트")
class BoardConcurrencyTests {

    private static final Long CLASS_ID = 1L;

    @Autowired private BoardService boardService;

    @Autowired private BoardJpaRepository boardJpaRepository;

    @Autowired private BoardCategoryJpaRepository boardCategoryJpaRepository;

    private Long categoryId;
    private Long boardId;

    @BeforeEach
    void setUp() {
        categoryId =
                boardCategoryJpaRepository
                        .save(
                                BoardCategoryJpaEntity.builder()
                                        .categoryName("자유")
                                        .classId(CLASS_ID)
                                        .createdBy("tester")
                                        .isActive(true)
                                        .sortOrder(1)
                                        .build())
                        .getId();
        boardId =
                boardService.register(
                        BoardDTO.builder()
                                .title("동시성")
                                .content("내용")
                                .writer("tester")
                                .classId(CLASS_ID)
                                .categoryId(categoryId)
                                .boardType(BoardType.NORMAL.name())
                                .build(),
                        1L);
    }

    @AfterEach
    void tearDown() {
        boardJpaRepository.deleteById(boardId);
        boardCategoryJpaRepository.deleteById(categoryId);
    }

    @Test
    @Disabled("#68 조회수를 읽고 덮어써 동시 요청에서 유실된다")
    @DisplayName("조회 10건을 동시에 보내면 조회수는 10이다")
    void concurrentViewsTest() throws Exception {
        runConcurrently(10, repeat(10, this::view));

        assertThat(board().getView()).isEqualTo(10);
    }

    @Test
    @Disabled("#68 좋아요 수를 읽고 덮어써 동시 요청에서 유실된다")
    @DisplayName("좋아요 10건을 동시에 보내면 좋아요 수는 10이다")
    void concurrentFavoritesTest() throws Exception {
        runConcurrently(10, repeat(10, this::favorite));

        assertThat(board().getFavorite()).isEqualTo(10);
    }

    @Test
    @Disabled("#68 싫어요 수를 읽고 덮어써 동시 요청에서 유실된다")
    @DisplayName("싫어요 10건을 동시에 보내면 싫어요 수는 10이다")
    void concurrentDislikesTest() throws Exception {
        runConcurrently(10, repeat(10, this::dislike));

        assertThat(board().getDislike()).isEqualTo(10);
    }

    @Test
    @Disabled("#68 게시글 행 전체를 덮어써 서로 다른 필드의 갱신도 유실된다")
    @DisplayName("조회·좋아요·싫어요 10건씩을 섞어 동시에 보내면 각각 10이다")
    void concurrentMixedTest() throws Exception {
        List<Callable<Object>> tasks = new ArrayList<>();
        tasks.addAll(repeat(10, this::view));
        tasks.addAll(repeat(10, this::favorite));
        tasks.addAll(repeat(10, this::dislike));
        Collections.shuffle(tasks);

        runConcurrently(30, tasks);

        BoardJpaEntity board = board();
        assertThat(board.getView()).isEqualTo(10);
        assertThat(board.getFavorite()).isEqualTo(10);
        assertThat(board.getDislike()).isEqualTo(10);
    }

    @Test
    @Disabled("#68 조회수를 읽고 덮어써 동시 요청에서 유실된다")
    @DisplayName("조회 100건을 동시에 보내면 조회수는 100이다")
    void highConcurrencyViewsTest() throws Exception {
        runConcurrently(100, repeat(100, this::view));

        assertThat(board().getView()).isEqualTo(100);
    }

    @RepeatedTest(5)
    @Disabled("#68 조회수를 읽고 덮어써 동시 요청에서 유실된다")
    @DisplayName("조회 20건을 동시에 보내면 조회수는 20이다(5회 반복)")
    void repeatedViewsTest() throws Exception {
        runConcurrently(20, repeat(20, this::view));

        assertThat(board().getView()).isEqualTo(20);
    }

    @Test
    @Disabled("#68 게시글 행 전체를 덮어써 서로 다른 필드의 갱신도 유실된다")
    @DisplayName("조회 120건과 좋아요·싫어요 40건씩을 스레드 50개로 보내면 각각 120, 40, 40이다")
    void stressMixedTest() throws Exception {
        List<Callable<Object>> tasks = new ArrayList<>();
        tasks.addAll(repeat(120, this::view));
        tasks.addAll(repeat(40, this::favorite));
        tasks.addAll(repeat(40, this::dislike));
        Collections.shuffle(tasks);

        runConcurrently(50, tasks);

        BoardJpaEntity board = board();
        assertThat(board.getView()).isEqualTo(120);
        assertThat(board.getFavorite()).isEqualTo(40);
        assertThat(board.getDislike()).isEqualTo(40);
    }

    private Object view() {
        return boardService.readOne(boardId);
    }

    private Object favorite() {
        return boardService.toggleFavorite(boardId);
    }

    private Object dislike() {
        return boardService.toggleDislike(boardId);
    }

    private List<Callable<Object>> repeat(int count, Callable<Object> task) {
        return Collections.nCopies(count, task);
    }

    private void runConcurrently(int threads, List<Callable<Object>> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            for (Future<Object> future : executor.invokeAll(tasks)) {
                future.get();
            }
        } finally {
            executor.shutdown();
        }
    }

    private BoardJpaEntity board() {
        return boardJpaRepository.findById(boardId).orElseThrow();
    }
}
