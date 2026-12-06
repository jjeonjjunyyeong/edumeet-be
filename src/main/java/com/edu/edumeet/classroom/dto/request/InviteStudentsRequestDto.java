package com.edu.edumeet.classroom.dto.request;

import java.util.List;
import lombok.Getter;

@Getter
public class InviteStudentsRequestDto {
    private List<String> emails;
}
