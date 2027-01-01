package com.edu.edumeet.board.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record BoardCategoryRequest(
        @NotBlank(message = "카테고리 이름은 필수 입력값입니다")
                @Size(max = 255, message = "카테고리 이름은 255자 이하여야 합니다")
                String categoryName,
        @Size(max = 255, message = "설명은 255자 이하여야 합니다") String description,
        Long parentId,
        boolean active,
        int sortOrder,
        @PositiveOrZero(message = "추천 기준값은 0 이상이어야 합니다") Integer recommendThreshold) {}
