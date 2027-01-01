package com.edu.edumeet.reply.presentation;

import com.edu.edumeet.board.presentation.BoardService;
import com.edu.edumeet.board.presentation.dto.PageRequestDTO;
import com.edu.edumeet.board.presentation.dto.PageResponseDTO;
import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.member.service.MemberService;
import com.edu.edumeet.reply.presentation.dto.ReplyDTO;
import com.edu.edumeet.reply.presentation.dto.ReplyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/class/{classId}/boards/{boardId}/replies")
@Log4j2
@RequiredArgsConstructor
public class ReplyController {

    private final ReplyService replyService;
    private final BoardService boardService;
    private final MemberService memberService;

    /**
     * 댓글 등록
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param request 등록할 댓글 정보
     * @return 등록된 댓글 ID
     */
    @Operation(summary = "댓글 등록", description = "POST 방식으로 댓글 등록 (parentReplyId가 있으면 대댓글)")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<Map<String, Long>> register(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Valid @RequestBody ReplyRequest request,
            @AuthenticationPrincipal LoginMember member) {

        log.info("댓글 등록 - 클래스 ID: {}, 게시글 ID: {}", classId, boardId);

        boardService.requireInClass(classId, boardId);

        // 부모 댓글 ID가 있는 경우 (대댓글)
        if (request.parentReplyId() != null) {
            // 부모 댓글이 존재하는지 확인
            ReplyDTO parentReply = replyService.read(request.parentReplyId());

            // 부모 댓글이 해당 게시글에 속하는지 확인
            if (!boardId.equals(parentReply.getBoardId())) {
                log.warn(
                        "잘못된 부모 댓글 - 요청 게시글 ID: {}, 부모 댓글 게시글 ID: {}",
                        boardId,
                        parentReply.getBoardId());
                throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
            }

            // 부모 댓글이 이미 대댓글인 경우 (최대 1계층까지만 허용)
            if (parentReply.isChildReply()) {
                throw new EduMeetException(ErrorCode.REPLY_DEPTH_EXCEEDED);
            }

            log.info("대댓글 등록 - 부모 댓글 ID: {}", request.parentReplyId());
        }

        Long reply_id =
                replyService.register(
                        ReplyDTO.builder()
                                .boardId(boardId)
                                .parentReplyId(request.parentReplyId())
                                .replyText(request.replyText())
                                .writer(member.email())
                                .build());

        Map<String, Long> resultMap = new HashMap<>();
        resultMap.put("reply_id", reply_id);

        return ResponseEntity.status(HttpStatus.CREATED).body(resultMap);
    }

    /**
     * 특정 댓글에 대댓글 등록 (편의 메서드)
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param parentId 부모 댓글 ID
     * @param request 등록할 대댓글 정보
     * @return 등록된 대댓글 ID
     */
    @Operation(summary = "대댓글 등록", description = "POST 방식으로 특정 댓글에 대댓글 등록")
    @PostMapping(value = "/{parentId}/reply", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<Map<String, Long>> registerChildReply(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "부모 댓글 ID", required = true) @PathVariable("parentId")
                    Long parentId,
            @Valid @RequestBody ReplyRequest request,
            @AuthenticationPrincipal LoginMember member) {

        log.info("대댓글 등록 - 클래스 ID: {}, 게시글 ID: {}, 부모 댓글 ID: {}", classId, boardId, parentId);

        boardService.requireInClass(classId, boardId);

        // 부모 댓글이 존재하는지 확인
        ReplyDTO parentReply = replyService.read(parentId);

        // 부모 댓글이 해당 게시글에 속하는지 확인
        if (!boardId.equals(parentReply.getBoardId())) {
            log.warn(
                    "잘못된 부모 댓글 - 요청 게시글 ID: {}, 부모 댓글 게시글 ID: {}",
                    boardId,
                    parentReply.getBoardId());
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        // 부모 댓글이 이미 대댓글인 경우 (최대 1계층까지만 허용)
        if (parentReply.isChildReply()) {
            throw new EduMeetException(ErrorCode.REPLY_DEPTH_EXCEEDED);
        }

        Long reply_id =
                replyService.register(
                        ReplyDTO.builder()
                                .boardId(boardId)
                                .parentReplyId(parentId)
                                .replyText(request.replyText())
                                .writer(member.email())
                                .build());

        Map<String, Long> resultMap = new HashMap<>();
        resultMap.put("reply_id", reply_id);

        return ResponseEntity.status(HttpStatus.CREATED).body(resultMap);
    }

    /**
     * 댓글 조회
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param replyId 조회할 댓글 ID
     * @return 조회된 댓글 정보
     */
    @Operation(summary = "댓글 조회", description = "GET 방식으로 특정 댓글 조회")
    @GetMapping("/{replyId}")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<ReplyDTO> read(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "댓글 ID", required = true) @PathVariable("replyId")
                    Long replyId) {

        log.info("댓글 조회 - 클래스 ID: {}, 게시글 ID: {}, 댓글 ID: {}", classId, boardId, replyId);

        boardService.requireInClass(classId, boardId);

        ReplyDTO replyDTO = replyService.read(replyId);

        // 댓글이 해당 게시글에 속하는지 확인
        if (!boardId.equals(replyDTO.getBoardId())) {
            log.warn(
                    "권한 없는 접근 시도 - 요청 게시글 ID: {}, 실제 댓글 게시글 ID: {}",
                    boardId,
                    replyDTO.getBoardId());
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        return ResponseEntity.ok(withNicknames(List.of(replyDTO)).get(0));
    }

    /**
     * 댓글 수정
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param replyId 수정할 댓글 ID
     * @param request 수정할 댓글 정보
     * @return 성공 메시지
     */
    @Operation(summary = "댓글 수정", description = "PUT 방식으로 특정 댓글 수정")
    @PutMapping(value = "/{replyId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<Map<String, String>> modify(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "댓글 ID", required = true) @PathVariable("replyId")
                    Long replyId,
            @Valid @RequestBody ReplyRequest request,
            @AuthenticationPrincipal LoginMember member) {

        log.info("댓글 수정 - 클래스 ID: {}, 게시글 ID: {}, 댓글 ID: {}", classId, boardId, replyId);

        boardService.requireInClass(classId, boardId);

        // 기존 댓글 정보 확인
        ReplyDTO existingReply = replyService.read(replyId);
        if (!boardId.equals(existingReply.getBoardId())) {
            log.warn(
                    "권한 없는 수정 시도 - 요청 게시글 ID: {}, 실제 댓글 게시글 ID: {}",
                    boardId,
                    existingReply.getBoardId());
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        replyService.modify(
                ReplyDTO.builder()
                        .id(replyId)
                        .replyText(request.replyText())
                        .writer(member.email())
                        .build());

        Map<String, String> resultMap = new HashMap<>();
        resultMap.put("result", "수정 완료");

        return ResponseEntity.ok(resultMap);
    }

    /**
     * 댓글 삭제
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param replyId 삭제할 댓글 ID
     */
    @Operation(summary = "댓글 삭제", description = "DELETE 방식으로 특정 댓글 삭제")
    @DeleteMapping("/{replyId}")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<Void> remove(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "댓글 ID", required = true) @PathVariable("replyId")
                    Long replyId,
            @AuthenticationPrincipal LoginMember member) {

        log.info("댓글 삭제 - 클래스 ID: {}, 게시글 ID: {}, 댓글 ID: {}", classId, boardId, replyId);

        boardService.requireInClass(classId, boardId);

        // 삭제하기 전에 댓글이 해당 게시글에 속하는지 확인
        ReplyDTO existingReply = replyService.read(replyId);
        if (!boardId.equals(existingReply.getBoardId())) {
            log.warn(
                    "권한 없는 삭제 시도 - 요청 게시글 ID: {}, 실제 댓글 게시글 ID: {}",
                    boardId,
                    existingReply.getBoardId());
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        replyService.remove(classId, replyId, member);

        return ResponseEntity.noContent().build();
    }

    /**
     * 특정 게시글의 댓글 목록 조회
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param pageRequestDTO 페이지 요청 정보
     * @return 페이징된 댓글 목록
     */
    @Operation(summary = "게시글별 댓글 목록", description = "GET 방식으로 특정 게시글의 댓글 목록 조회")
    @GetMapping
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<PageResponseDTO<ReplyDTO>> getList(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "페이지 요청 정보") PageRequestDTO pageRequestDTO) {

        log.info(
                "게시글 댓글 목록 조회 - 클래스 ID: {}, 게시글 ID: {}, 페이지: {}", classId, boardId, pageRequestDTO);

        boardService.requireInClass(classId, boardId);

        PageResponseDTO<ReplyDTO> responseDTO =
                replyService.getListOfBoard(boardId, pageRequestDTO);
        withNicknames(responseDTO.getDtoList());

        return ResponseEntity.ok(responseDTO);
    }

    /**
     * 특정 게시글의 계층형 댓글 목록 조회 최상위 댓글만 페이징하고, 각 최상위 댓글의 대댓글은 모두 포함
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param pageRequestDTO 페이지 요청 정보
     * @return 페이징된 계층형 댓글 목록
     */
    @Operation(summary = "게시글별 계층형 댓글 목록", description = "GET 방식으로 특정 게시글의 계층형 댓글 목록 조회 (대댓글 포함)")
    @GetMapping("/hierarchical")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<PageResponseDTO<ReplyDTO>> getHierarchicalList(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "페이지 요청 정보") PageRequestDTO pageRequestDTO) {

        log.info(
                "게시글 계층형 댓글 목록 조회 - 클래스 ID: {}, 게시글 ID: {}, 페이지: {}",
                classId,
                boardId,
                pageRequestDTO);

        boardService.requireInClass(classId, boardId);

        PageResponseDTO<ReplyDTO> responseDTO =
                replyService.getHierarchicalListOfBoard(boardId, pageRequestDTO);
        withNicknames(responseDTO.getDtoList());

        return ResponseEntity.ok(responseDTO);
    }

    /**
     * 특정 댓글의 대댓글 목록 조회
     *
     * @param classId 클래스 ID
     * @param boardId 게시글 ID
     * @param parentId 부모 댓글 ID
     * @return 대댓글 목록
     */
    @Operation(summary = "댓글별 대댓글 목록", description = "GET 방식으로 특정 댓글의 대댓글 목록 조회")
    @GetMapping("/{parentId}/children")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<List<ReplyDTO>> getChildReplies(
            @Parameter(description = "클래스 ID", required = true) @PathVariable("classId")
                    Long classId,
            @Parameter(description = "게시글 ID", required = true) @PathVariable("boardId")
                    Long boardId,
            @Parameter(description = "부모 댓글 ID", required = true) @PathVariable("parentId")
                    Long parentId) {

        log.info("댓글 대댓글 목록 조회 - 클래스 ID: {}, 게시글 ID: {}, 부모 댓글 ID: {}", classId, boardId, parentId);

        boardService.requireInClass(classId, boardId);

        // 부모 댓글이 해당 게시글에 속하는지 확인
        ReplyDTO parentReply = replyService.read(parentId);
        if (!boardId.equals(parentReply.getBoardId())) {
            log.warn(
                    "권한 없는 접근 시도 - 요청 게시글 ID: {}, 실제 부모 댓글 게시글 ID: {}",
                    boardId,
                    parentReply.getBoardId());
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        List<ReplyDTO> childReplies = replyService.getChildReplies(parentId);

        return ResponseEntity.ok(withNicknames(childReplies));
    }

    private List<ReplyDTO> withNicknames(List<ReplyDTO> replies) {
        List<ReplyDTO> all =
                replies.stream()
                        .flatMap(
                                reply ->
                                        Stream.concat(
                                                Stream.of(reply), reply.getChildren().stream()))
                        .toList();
        Map<String, String> nicknames =
                memberService.findNicknames(
                        all.stream().map(ReplyDTO::getWriter).collect(Collectors.toSet()));
        all.forEach(reply -> reply.setWriter(nicknames.get(reply.getWriter())));
        return replies;
    }
}
