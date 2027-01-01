package com.edu.edumeet.homework.presentation.dto;

import com.edu.edumeet.attachment.domain.Attachment;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SubmissionRequest(
        @Size(max = 20000, message = "제출 내용은 20000자 이하여야 합니다") String content,
        @NotEmpty(message = "첨부파일은 필수입니다") List<Attachment> attachmentFiles) {}
