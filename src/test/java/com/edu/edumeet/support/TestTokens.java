package com.edu.edumeet.support;

import com.edu.edumeet.config.jwt.JwtService;
import com.edu.edumeet.member.domain.Member;
import com.edu.edumeet.member.repository.MemberRepository;

public final class TestTokens {

    private TestTokens() {}

    public static String bearer(
            MemberRepository memberRepository, JwtService jwtService, String email) {
        Member member =
                memberRepository.save(
                        Member.builder()
                                .email(email)
                                .password("password")
                                .nickname("tester")
                                .build());
        return "Bearer " + jwtService.generateAccessToken(member.getId(), email);
    }
}
