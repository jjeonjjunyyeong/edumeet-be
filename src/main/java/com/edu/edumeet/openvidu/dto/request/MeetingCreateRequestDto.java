package com.edu.edumeet.openvidu.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MeetingCreateRequestDto {
    @NotBlank(message = "강의 제목은 필수입니다")
    @Size(max = 100, message = "강의 제목은 100자 이하여야 합니다")
    private String title;

    @Size(max = 500, message = "강의 설명은 500자 이하여야 합니다")
    private String description;

    @NotNull(message = "클래스 ID는 필수입니다")
    private Long classId;
}
