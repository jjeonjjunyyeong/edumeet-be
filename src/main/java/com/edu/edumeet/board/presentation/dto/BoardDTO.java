package com.edu.edumeet.board.presentation.dto;

import com.edu.edumeet.attachment.presentation.dto.AttachmentDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 게시글 DTO 게시글 정보를 전송하기 위한 데이터 객체 */
@Schema(description = "게시글 정보")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class BoardDTO {

    @Schema(description = "게시글 ID", example = "1")
    private Long id;

    @Schema(description = "게시글 제목", example = "안녕하세요", required = true)
    private String title;

    @Schema(description = "게시글 내용", example = "게시글 내용입니다", required = true)
    private String content;

    @Schema(description = "작성자", example = "홍길동", required = true)
    private String writer;

    @Schema(description = "클래스 ID", example = "1", required = true)
    private Long classId;

    @Schema(description = "카테고리 ID", example = "1")
    private Long categoryId;

    @Schema(
            description = "게시글 타입 (NORMAL: 일반, NOTICE: 공지사항, RECOMMENDED: 추천게시글)",
            example = "NORMAL")
    private String boardType;

    @Schema(description = "조회수", example = "0")
    private long view;

    @Schema(description = "좋아요 수", example = "0")
    private long favorite;

    @Schema(description = "싫어요 수", example = "0")
    private long dislike;

    // 첨부파일 정보 (이미지 DTO 목록)
    @Schema(description = "게시글 이미지 목록")
    private List<AttachmentDTO> boardImages;

    @Schema(description = "등록일시", example = "2025-07-23T19:32:00")
    private LocalDateTime regDate;

    @Schema(description = "수정일시", example = "2025-07-23T19:32:00")
    private LocalDateTime modDate;
}
