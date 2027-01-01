package com.edu.edumeet.reply.application;

import com.edu.edumeet.board.application.BoardRepository;
import com.edu.edumeet.board.presentation.dto.PageRequestDTO;
import com.edu.edumeet.board.presentation.dto.PageResponseDTO;
import com.edu.edumeet.classroom.service.ClassAuthorization;
import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.reply.presentation.ReplyService;
import com.edu.edumeet.reply.presentation.dto.ReplyDTO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class ReplyServiceImpl implements ReplyService {

    private final ReplyRepository replyRepository;
    private final BoardRepository boardRepository;
    private final ClassAuthorization classAuthorization;

    /**
     * 댓글 등록
     *
     * @param replyDTO 등록할 댓글 정보
     * @return 등록된 댓글의 ID
     */
    @Override
    public Long register(ReplyDTO replyDTO) {
        log.info("댓글 등록 - 게시글 ID: {}", replyDTO.getBoardId());

        // 모든 댓글에 공통으로 적용되는 유효성 검사
        if (replyDTO.getReplyText() == null || replyDTO.getReplyText().trim().isEmpty()) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }

        if (replyDTO.getReplyText().trim().length() > 255) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }

        if (boardRepository.findById(replyDTO.getBoardId()).isEmpty()) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }

        // 부모 댓글 ID가 있는 경우 (대댓글) - 추가 검증
        if (replyDTO.getParentReplyId() != null) {
            // 부모 댓글 조회
            ReplyDTO parentReply = replyRepository.read(replyDTO.getParentReplyId());
            if (parentReply == null) {
                throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
            }

            // 부모 댓글이 이미 대댓글인 경우 (최대 1계층까지만 허용)
            if (parentReply.getDepth() > 0) {
                throw new EduMeetException(ErrorCode.REPLY_DEPTH_EXCEEDED);
            }

            // 다른 게시글의 댓글에 대한 대댓글 못달게
            if (!parentReply.getBoardId().equals(replyDTO.getBoardId())) {
                throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
            }

            // 대댓글 깊이 설정
            replyDTO.setDepth(1);
        } else {
            // 최상위 댓글
            replyDTO.setDepth(0);
        }

        return replyRepository.register(replyDTO);
    }

    /**
     * 댓글 조회
     *
     * @param reply_id 조회할 댓글 ID
     * @return 조회된 댓글 정보
     */
    @Override
    public ReplyDTO read(Long reply_id) {
        log.info("댓글 조회: {}", reply_id);
        ReplyDTO reply = replyRepository.read(reply_id);
        if (reply == null) {
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }
        return reply;
    }

    /**
     * 댓글 수정
     *
     * @param replyDTO 수정할 댓글 정보
     */
    @Override
    public void modify(ReplyDTO replyDTO) {
        log.info("댓글 수정: {}", replyDTO.getId());

        // 댓글 내용 유효성 검사
        if (replyDTO.getReplyText() == null || replyDTO.getReplyText().trim().isEmpty()) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }

        if (replyDTO.getReplyText().trim().length() > 255) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }

        // 댓글 존재 여부 확인
        ReplyDTO existingReply = replyRepository.read(replyDTO.getId());
        if (existingReply == null) {
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        if (!existingReply.getWriter().equals(replyDTO.getWriter())) {
            throw new AccessDeniedException("작성자가 아니다");
        }

        replyRepository.modify(replyDTO);
    }

    /**
     * 댓글 삭제
     *
     * @param classId 클래스 ID
     * @param reply_id 삭제할 댓글 ID
     * @param member 요청한 회원
     */
    @Override
    public void remove(Long classId, Long reply_id, LoginMember member) {
        log.info("댓글 삭제: {}", reply_id);

        // 댓글 존재 여부 확인
        ReplyDTO existingReply = replyRepository.read(reply_id);
        if (existingReply == null) {
            throw new EduMeetException(ErrorCode.REPLY_NOT_FOUND);
        }

        if (!existingReply.getWriter().equals(member.email())
                && !classAuthorization.isOwner(classId, member.memberId())) {
            throw new AccessDeniedException("작성자도 방장도 아니다");
        }

        replyRepository.remove(reply_id);
    }

    /**
     * 특정 게시글의 댓글 목록 조회
     *
     * @param board_id 게시글 ID
     * @param pageRequestDTO 페이지 요청 정보
     * @return 페이징된 댓글 목록
     */
    @Override
    public PageResponseDTO<ReplyDTO> getListOfBoard(Long board_id, PageRequestDTO pageRequestDTO) {
        log.info("게시글 {}의 댓글 목록 조회, 페이지: {}", board_id, pageRequestDTO);
        return replyRepository.getListOfBoard(board_id, pageRequestDTO);
    }

    /**
     * 특정 게시글의 계층형 댓글 목록 조회 (페이징) 최상위 댓글만 페이징하고, 각 최상위 댓글의 대댓글은 모두 포함
     *
     * @param board_id 게시글 ID
     * @param pageRequestDTO 페이지 요청 정보
     * @return 페이징된 계층형 댓글 목록
     */
    @Override
    public PageResponseDTO<ReplyDTO> getHierarchicalListOfBoard(
            Long board_id, PageRequestDTO pageRequestDTO) {
        log.info("게시글 {}의 계층형 댓글 목록 조회, 페이지: {}", board_id, pageRequestDTO);
        return replyRepository.getHierarchicalListOfBoard(board_id, pageRequestDTO);
    }

    /**
     * 특정 부모 댓글의 대댓글 목록 조회
     *
     * @param parent_id 부모 댓글 ID
     * @return 대댓글 목록
     */
    @Override
    public List<ReplyDTO> getChildReplies(Long parent_id) {
        log.info("부모 댓글 {}의 대댓글 목록 조회", parent_id);
        return replyRepository.getChildReplies(parent_id);
    }

    /**
     * 특정 댓글이 대댓글을 가지고 있는지 확인
     *
     * @param reply_id 댓글 ID
     * @return 대댓글 존재 여부
     */
    @Override
    public boolean hasChildReplies(Long reply_id) {
        log.info("댓글 {}의 대댓글 존재 여부 확인", reply_id);
        return replyRepository.hasChildReplies(reply_id);
    }
}
