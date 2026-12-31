package com.edu.edumeet.member.controller;

import com.edu.edumeet.member.dto.request.OAuth2TokenRequest;
import com.edu.edumeet.member.dto.response.TokenResponseDto;
import com.edu.edumeet.member.service.MemberService;
import com.edu.edumeet.member.service.OAuth2CodeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/oauth2")
@RequiredArgsConstructor
public class OAuth2TokenController {

    private final OAuth2CodeService oauth2CodeService;
    private final MemberService memberService;

    @PostMapping("/token")
    public ResponseEntity<TokenResponseDto> exchangeCode(
            @Valid @RequestBody OAuth2TokenRequest request) {
        Long memberId = oauth2CodeService.consume(request.code());
        return ResponseEntity.ok(memberService.issueTokens(memberId));
    }
}
