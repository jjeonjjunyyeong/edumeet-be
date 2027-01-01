package com.edu.edumeet.board.presentation.dto;

import com.edu.edumeet.attachment.presentation.dto.AttachmentDTO;
import com.edu.edumeet.board.domain.BoardType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record BoardRequest(
        @NotEmpty(message = "제목은 필수 입력값입니다") @Size(max = 50, message = "제목은 1자 이상 50자 이하여야 합니다")
                String title,
        @NotEmpty(message = "내용은 필수 입력값입니다") @Size(max = 20000, message = "내용은 20000자 이하여야 합니다")
                String content,
        Long categoryId,
        BoardType boardType,
        List<AttachmentDTO> boardImages) {}
