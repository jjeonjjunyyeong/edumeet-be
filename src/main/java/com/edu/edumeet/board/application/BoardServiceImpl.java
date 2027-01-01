package com.edu.edumeet.board.application;

import com.edu.edumeet.attachment.domain.Attachment;
import com.edu.edumeet.attachment.presentation.AttachmentService;
import com.edu.edumeet.attachment.presentation.dto.AttachmentAdapter;
import com.edu.edumeet.board.domain.Board;
import com.edu.edumeet.board.domain.BoardCategory;
import com.edu.edumeet.board.domain.BoardType;
import com.edu.edumeet.board.presentation.BoardService;
import com.edu.edumeet.board.presentation.dto.*;
import com.edu.edumeet.classroom.service.ClassAuthorization;
import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.reply.application.ReplyRepository;
import com.edu.edumeet.s3.util.S3Uploader;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 게시판 서비스 구현체 DDD의 애플리케이션 계층에서 도메인 모델을 사용하여 비즈니스 로직을 처리 */
@Service
@Log4j2
@RequiredArgsConstructor
@Transactional
public class BoardServiceImpl implements BoardService {

    private final ModelMapper modelMapper;
    private final BoardRepository boardRepository;
    private final BoardCategoryRepository boardCategoryRepository;
    private final ReplyRepository replyRepository;
    private final S3Uploader s3Uploader;
    private final AttachmentAdapter attachmentAdapter;
    private final AttachmentService attachmentService;
    private final ClassAuthorization classAuthorization;

    private BoardDTO convertToBoardDTO(BoardListAllDTO dto) {
        BoardDTO boardDTO =
                BoardDTO.builder()
                        .id(dto.getId())
                        .title(dto.getTitle())
                        .writer(dto.getWriter())
                        .regDate(dto.getRegDate())
                        .classId(dto.getClassId())
                        .categoryId(dto.getCategoryId())
                        .boardType(dto.getBoardType() != null ? dto.getBoardType().name() : null)
                        .view(dto.getView())
                        .favorite(dto.getFavorite())
                        .dislike(dto.getDislike())
                        .boardImages(dto.getBoardImages())
                        .build();

        return boardDTO;
    }

    @Override
    public Long register(BoardDTO boardDTO, Long memberId) {
        validateBoardData(boardDTO);
        validateCategoryExists(boardDTO.getCategoryId());

        Board board = dtoToDomain(boardDTO);
        requireOwnerToPin(board, memberId);
        Long savedId = boardRepository.save(board);

        // 서비스 계층에서 예외 처리
        if (savedId == null) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }

        return savedId;
    }

    @Override
    public void addImageToBoard(Long boardId, String uuid, String fileName) {
        Board board = findBoardByIdOrThrow(boardId);
        board.addImage(uuid, fileName);

        // Board 도메인 객체 저장
        Long savedId = boardRepository.save(board);
        validateSaveResult(savedId);

        // Attachment 도메인 객체 생성 및 저장
        Attachment attachment =
                Attachment.builder()
                        .uuid(uuid)
                        .fileName(fileName)
                        .ord(board.getImages().size() - 1) // 방금 추가된 이미지의 순서
                        .img(true) // 게시판 이미지는 항상 이미지로 간주
                        .domain("board")
                        .referenceId(boardId)
                        .build();

        // Attachment 정보는 BoardRepositoryImpl에서 BoardFileUploadJpaEntity로 저장됨

        log.info("게시글 {}에 이미지 추가 완료: UUID={}, fileName={}", boardId, uuid, fileName);
    }

    @Override
    @Transactional
    public BoardDTO readOne(Long id) {
        Board board = findBoardByIdOrThrow(id);

        // 조회수 증가 (불변 객체 패턴 사용)
        Board updatedBoard = board.increaseView();
        Long savedId = boardRepository.save(updatedBoard);
        validateSaveResult(savedId);

        return domainToDto(updatedBoard, s3Uploader);
    }

    @Override
    public void modify(BoardDTO boardDTO, Long memberId) {
        Board board = findBoardByIdOrThrow(boardDTO.getId());

        if (!board.getWriter().equals(boardDTO.getWriter())) {
            throw new AccessDeniedException("작성자가 아니다");
        }

        // 유효성 검증
        validateBoardData(boardDTO);

        // 카테고리 변경 시 존재 여부 검증
        if (boardDTO.getCategoryId() != null
                && !boardDTO.getCategoryId().equals(board.getCategoryId())) {
            validateCategoryExists(boardDTO.getCategoryId());
        }

        // 체이닝을 통한 일관된 변경 처리
        Board modifiedBoard =
                board.changeBoardTypeFromString(boardDTO.getBoardType())
                        .change(boardDTO.getTitle(), boardDTO.getContent())
                        .changeBoardImages(boardDTO.getBoardImages());

        if (modifiedBoard.getBoardType() != board.getBoardType()) {
            requireOwnerToPin(modifiedBoard, memberId);
        }

        // 수정된 게시글 저장
        Long savedId = boardRepository.save(modifiedBoard);
        validateSaveResult(savedId);

        // 파일 업로드 처리
        handleFileOperations(boardDTO);
    }

    @Override
    public void remove(Long id, LoginMember member) {
        requireWriterOrOwner(findBoardByIdOrThrow(id), member);

        // 게시글 논리적 삭제
        boardRepository.deleteById(id);

        // 관련 Attachment 정보는 유지 (게시글 복원 시 필요할 수 있음)
        // 실제 S3 파일은 삭제하지 않음 (다른 곳에서 참조할 수 있음)
        log.info("게시글 {} 삭제 완료 (관련 파일 정보는 유지)", id);
    }

    @Override
    @Transactional
    public void restore(Long classId, Long id, LoginMember member) {
        // 삭제된 게시글 포함하여 조회
        Board board = findBoardByIdIncludeDeletedOrThrow(id);

        if (!classId.equals(board.getClassId())) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }
        requireWriterOrOwner(board, member);

        // 이미 삭제되지 않은 상태인지 확인
        if (!board.isDeleted()) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_DELETED);
        }

        // 게시글 복원
        boolean restored = boardRepository.restoreById(id);
        if (!restored) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }
    }

    @Override
    public PageResponseDTO<BoardDTO> list(PageRequestDTO pageRequestDTO) {
        String[] types = pageRequestDTO.getTypes();
        String keyword = pageRequestDTO.getKeyword();
        Long classId = pageRequestDTO.getClassId();
        Long categoryId = pageRequestDTO.getCategoryId();
        String boardType = pageRequestDTO.getBoardType();
        Pageable pageable = pageRequestDTO.getPageable("id");

        Page<BoardListAllDTO> allResult =
                boardRepository.searchWithAll(
                        types, keyword, classId, categoryId, boardType, pageable);

        List<BoardDTO> dtoList =
                allResult.getContent().stream()
                        .map(this::convertToBoardDTO)
                        .collect(Collectors.toList());

        return buildPageResponse(pageRequestDTO, dtoList, (int) allResult.getTotalElements());
    }

    @Override
    public PageResponseDTO<BoardListReplyCountDTO> listWithReplyCount(
            PageRequestDTO pageRequestDTO) {
        String[] types = pageRequestDTO.getTypes();
        String keyword = pageRequestDTO.getKeyword();
        Pageable pageable = pageRequestDTO.getPageable("id");

        Page<BoardListReplyCountDTO> result =
                boardRepository.searchWithReplyCount(types, keyword, pageable);

        return buildPageResponse(
                pageRequestDTO, result.getContent(), (int) result.getTotalElements());
    }

    @Override
    public PageResponseDTO<BoardListAllDTO> listWithAll(PageRequestDTO pageRequestDTO) {
        String[] types = pageRequestDTO.getTypes();
        String keyword = pageRequestDTO.getKeyword();
        Pageable pageable = pageRequestDTO.getPageable("id");
        Long classId = pageRequestDTO.getClassId();
        Long categoryId = pageRequestDTO.getCategoryId();
        String boardType = pageRequestDTO.getBoardType();

        Page<BoardListAllDTO> result =
                boardRepository.searchWithAll(
                        types, keyword, classId, categoryId, boardType, pageable);

        return buildPageResponseWithAll(
                pageRequestDTO, result.getContent(), (int) result.getTotalElements());
    }

    @Override
    @Transactional
    public long toggleFavorite(Long id) {
        Board board = findBoardByIdOrThrow(id);
        int recommendThreshold = getRecommendThreshold(board);

        Board updatedBoard = board.increaseFavorite(recommendThreshold);
        Long savedId = boardRepository.save(updatedBoard);
        validateSaveResult(savedId);

        return updatedBoard.getFavorite();
    }

    @Override
    @Transactional
    public long toggleDislike(Long id) {
        Board board = findBoardByIdOrThrow(id);

        Board updatedBoard = board.increaseDislike();

        Long savedId = boardRepository.save(updatedBoard);
        validateSaveResult(savedId);

        return updatedBoard.getDislike();
    }

    @Override
    @Transactional(readOnly = true)
    public void requireInClass(Long classId, Long id) {
        if (!boardRepository.existsInClass(id, classId)) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }
    }

    private void requireWriterOrOwner(Board board, LoginMember member) {
        if (!board.getWriter().equals(member.email())
                && !classAuthorization.isOwner(board.getClassId(), member.memberId())) {
            throw new AccessDeniedException("작성자도 방장도 아니다");
        }
    }

    private void requireOwnerToPin(Board board, Long memberId) {
        if (board.getBoardType() != BoardType.NORMAL
                && !classAuthorization.isOwner(board.getClassId(), memberId)) {
            throw new AccessDeniedException("공지와 추천 글은 방장만 지정한다");
        }
    }

    private void validateCategoryExists(Long categoryId) {
        if (categoryId != null) {
            Optional<BoardCategory> categoryResult = boardCategoryRepository.findById(categoryId);
            if (categoryResult.isEmpty()) {
                throw new EduMeetException(ErrorCode.CATEGORY_NOT_FOUND);
            }
        }
    }

    private Board findBoardByIdOrThrow(Long id) {
        Optional<Board> result = boardRepository.findById(id);
        if (result.isEmpty()) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }
        return result.get();
    }

    private Board findBoardByIdIncludeDeletedOrThrow(Long id) {
        Optional<Board> result = boardRepository.findByIdIncludeDeleted(id);
        if (result.isEmpty()) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }
        return result.get();
    }

    private void validateSaveResult(Long savedId) {
        if (savedId == null) {
            throw new EduMeetException(ErrorCode.BOARD_NOT_FOUND);
        }
    }

    private int getRecommendThreshold(Board board) {
        int recommendThreshold = 10; // 기본값

        if (board.getCategoryId() != null) {
            Optional<BoardCategory> categoryResult =
                    boardCategoryRepository.findById(board.getCategoryId());
            if (categoryResult.isPresent()) {
                recommendThreshold = categoryResult.get().getRecommendThreshold();
            }
        }

        return recommendThreshold;
    }

    private void handleFileOperations(BoardDTO boardDTO) {
        // 파일 정보는 BoardRepositoryImpl.save()에서 BoardFileUploadJpaEntity로 처리됨
        // Board 도메인 객체의 images 컬렉션을 통해 파일 정보가 저장됨

        if (boardDTO.getBoardImages() != null && !boardDTO.getBoardImages().isEmpty()) {
            log.info(
                    "게시글 {}의 이미지 {}개가 BoardRepositoryImpl에서 처리됨",
                    boardDTO.getId(),
                    boardDTO.getBoardImages().size());
        }
    }

    private <T> PageResponseDTO<T> buildPageResponse(
            PageRequestDTO pageRequestDTO, List<T> dtoList, int total) {
        return PageResponseDTO.<T>of()
                .page(pageRequestDTO.getPage())
                .size(pageRequestDTO.getSize())
                .dtoList(dtoList)
                .total(total)
                .build();
    }

    private <T> PageResponseDTO<T> buildPageResponseWithAll(
            PageRequestDTO pageRequestDTO, List<T> dtoList, int total) {
        return PageResponseDTO.<T>of()
                .page(pageRequestDTO.getPage())
                .size(pageRequestDTO.getSize())
                .dtoList(dtoList)
                .total(total)
                .build();
    }

    private void validateBoardData(BoardDTO boardDTO) {
        if (boardDTO.getTitle() == null || boardDTO.getTitle().isEmpty()) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }

        if (boardDTO.getTitle().length() > 50) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }
    }
}
