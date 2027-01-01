package com.edu.edumeet.openvidu.controller;

import com.edu.edumeet.exception.EduMeetException;
import com.edu.edumeet.exception.ErrorCode;
import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.openvidu.dto.request.MeetingCreateRequestDto;
import com.edu.edumeet.openvidu.dto.response.ClassMeetingInfoResponseDto;
import com.edu.edumeet.openvidu.service.OpenviduService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/meetingroom")
@RequiredArgsConstructor
@Log4j2
public class OpenviduController {

    private final OpenviduService openviduService;

    @PostMapping("/token")
    @PreAuthorize(
            "@classAuthorization.isMember(#meetingCreateRequestDto.classId, principal.memberId)")
    public ResponseEntity<Map<String, Object>> createToken(
            @AuthenticationPrincipal LoginMember member,
            @Valid @RequestBody MeetingCreateRequestDto meetingCreateRequestDto) {

        log.info(
                "토큰 생성 요청 - memberId: {}, title: {}, classId: {}",
                member.memberId(),
                meetingCreateRequestDto.getTitle(),
                meetingCreateRequestDto.getClassId());

        // 미팅 생성
        openviduService.create(meetingCreateRequestDto);
        log.info("미팅 생성 완료");

        // 토큰 생성
        Map<String, Object> tokenResult =
                openviduService.createToken(meetingCreateRequestDto.getTitle(), member.email());
        log.info("토큰 생성 완료 - roomName: {}", meetingCreateRequestDto.getTitle());

        return ResponseEntity.ok(tokenResult);
    }

    @PatchMapping("/{meetingId}")
    public ResponseEntity<Map<String, String>> endMeeting(
            @AuthenticationPrincipal LoginMember member, @PathVariable Long meetingId) {
        openviduService.endMeeting(member.memberId(), meetingId);
        return ResponseEntity.ok(Map.of("message", "화상강의를 완료하였습니다."));
    }

    @GetMapping("/{classId}")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<List<ClassMeetingInfoResponseDto>> getLiveList(
            @PathVariable Long classId) {
        return ResponseEntity.ok(openviduService.getMeetingList(classId));
    }

    @GetMapping("/room/{roomName}")
    public ResponseEntity<Map<String, Object>> getRoomInfo(@PathVariable String roomName) {
        Map<String, Object> roomInfo = openviduService.getRoomInfo(roomName);

        if (roomInfo == null) {
            throw new EduMeetException(ErrorCode.MEETING_NOT_FOUND);
        }

        return ResponseEntity.ok(roomInfo);
    }
}
