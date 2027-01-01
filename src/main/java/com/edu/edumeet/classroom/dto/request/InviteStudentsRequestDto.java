package com.edu.edumeet.classroom.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;

@Getter
public class InviteStudentsRequestDto {
    @NotNull(message = "초대할 이메일이 필요합니다.")
    private List<
                    @NotNull(message = "이메일이 필요합니다.")
                    @Size(max = 100, message = "이메일은 100자 이하여야 합니다.") String>
            emails;
}
