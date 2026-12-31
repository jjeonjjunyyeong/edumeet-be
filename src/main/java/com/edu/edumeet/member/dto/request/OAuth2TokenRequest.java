package com.edu.edumeet.member.dto.request;

import jakarta.validation.constraints.NotBlank;

public record OAuth2TokenRequest(@NotBlank(message = "코드가 필요합니다.") String code) {}
