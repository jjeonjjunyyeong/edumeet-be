package com.edu.edumeet.member.controller;

import com.edu.edumeet.email.presentation.dto.request.EmailRequest;
import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.dto.request.LoginRequestDto;
import com.edu.edumeet.member.dto.request.RefreshTokenRequest;
import com.edu.edumeet.member.dto.request.SignupRequestDto;
import com.edu.edumeet.member.dto.response.SignupResponseDto;
import com.edu.edumeet.member.dto.response.TokenResponseDto;
import com.edu.edumeet.member.service.MemberService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

    private static final int MAX_SEARCH_RESULTS = 20;

    private final MemberService memberService;

    @PostMapping("/signup")
    public ResponseEntity<Map<String, String>> signup(
            @RequestBody SignupRequestDto signupRequestDto) {
        memberService.signup(signupRequestDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "회원가입이 완료되었습니다."));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponseDto> login(@RequestBody LoginRequestDto loginRequestDto) {
        return ResponseEntity.ok(memberService.login(loginRequestDto));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, String>> getCurrentUser(
            @AuthenticationPrincipal LoginMember loginMember) {
        Member member = memberService.getMemberById(loginMember.memberId());

        return ResponseEntity.ok(
                Map.of(
                        "email", member.getEmail(),
                        "nickname", member.getNickname()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponseDto> refreshToken(
            @RequestBody RefreshTokenRequest refreshTokenRequest) {
        TokenResponseDto tokenResponse = memberService.refreshAccessToken(refreshTokenRequest);
        return ResponseEntity.ok(tokenResponse);
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @AuthenticationPrincipal LoginMember loginMember) {
        memberService.logout(loginMember.memberId());
        return ResponseEntity.ok(Map.of("message", "로그아웃이 완료되었습니다."));
    }

    @GetMapping("/email-check")
    public ResponseEntity<Map<String, String>> emailCheck(@RequestBody EmailRequest emailRequest) {
        memberService.emailCheck(emailRequest);
        return ResponseEntity.ok().body(Map.of("message", "사용할 수 있는 이메일입니다."));
    }

    @GetMapping("/search")
    public ResponseEntity<List<SignupResponseDto>> searchMembersByEmail(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (page < 0 || size <= 0 || size > 100) {
            throw new EduMeetException(ErrorCode.INVALID_INPUT);
        }

        List<SignupResponseDto> results = memberService.searchByEmail(keyword);

        long start = (long) page * size;
        int total = Math.min(results.size(), MAX_SEARCH_RESULTS);

        if (start >= total) {
            return ResponseEntity.ok(List.of());
        }

        int end = (int) Math.min(start + size, total);

        return ResponseEntity.ok(results.subList((int) start, end));
    }
}
