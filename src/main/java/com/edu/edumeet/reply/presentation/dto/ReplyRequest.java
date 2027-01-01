package com.edu.edumeet.reply.presentation.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record ReplyRequest(
        @NotEmpty(message = "비어있으면 안된다.") @Size(max = 255, message = "댓글내용은 1~255이하")
                String replyText,
        Long parentReplyId) {}
