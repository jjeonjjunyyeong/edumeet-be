package com.edu.edumeet.homework.presentation.dto;

import com.edu.edumeet.attachment.presentation.dto.AttachmentDTO;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AssignmentRequest(
        @NotEmpty(message = "과제 제목은 필수입니다") @Size(max = 200, message = "과제 제목은 1자 이상 200자 이하여야 합니다")
                String title,
        @Size(max = 20000, message = "과제 설명은 20000자 이하여야 합니다") String description,
        List<AttachmentDTO> attachmentFiles) {}
