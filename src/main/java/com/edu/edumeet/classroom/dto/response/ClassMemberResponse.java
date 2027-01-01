package com.edu.edumeet.classroom.dto.response;

import com.edu.edumeet.member.domain.Member;

public record ClassMemberResponse(Long memberId, String email, String nickname) {

    public static ClassMemberResponse from(Member member) {
        return new ClassMemberResponse(member.getId(), member.getEmail(), member.getNickname());
    }
}
