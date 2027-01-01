package com.edu.edumeet.classroom.service;

import com.edu.edumeet.classroom.domain.ClassRoom;
import com.edu.edumeet.classroom.repository.ClassMemberRepository;
import com.edu.edumeet.classroom.repository.ClassRepository;
import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ClassAuthorization {

    private final ClassRepository classRepository;
    private final ClassMemberRepository classMemberRepository;

    // 방장은 class_member에 행이 없다
    public boolean isMember(Long classId, Long memberId) {
        return isOwner(classId, memberId)
                || classMemberRepository.existsByClassRoomIdAndMemberId(classId, memberId);
    }

    public boolean isStudent(Long classId, Long memberId) {
        return !isOwner(classId, memberId)
                && classMemberRepository.existsByClassRoomIdAndMemberId(classId, memberId);
    }

    public boolean isOwner(Long classId, Long memberId) {
        ClassRoom classRoom =
                classRepository
                        .findByIdAndIsDeletedFalse(classId)
                        .orElseThrow(() -> new EduMeetException(ErrorCode.CLASS_NOT_FOUND));
        return classRoom.getMember().getId().equals(memberId);
    }
}
