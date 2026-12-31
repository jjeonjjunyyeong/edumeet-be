package com.edu.edumeet.openvidu.controller;

import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.openvidu.dto.request.MeetingCreateRequestDto;
import com.edu.edumeet.openvidu.dto.response.ClassMeetingInfoResponseDto;
import com.edu.edumeet.openvidu.service.OpenviduService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/meetingroom")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Log4j2
public class OpenviduController {

    private final OpenviduService openviduService;

    @PostMapping("/token")
    public ResponseEntity<Map<String, Object>> createToken(
            @AuthenticationPrincipal LoginMember member,
            @RequestBody MeetingCreateRequestDto meetingCreateRequestDto) {

        log.info(
                "토큰 생성 요청 - member: {}, title: {}, classId: {}",
                member.email(),
                meetingCreateRequestDto.getTitle(),
                meetingCreateRequestDto.getClassId());

        // 미팅 생성
        openviduService.create(member.memberId(), meetingCreateRequestDto);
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
        openviduService.endMeeting(member.email(), meetingId);
        return ResponseEntity.ok(Map.of("message", "화상강의를 완료하였습니다."));
    }

    @GetMapping("/{classId}")
    public ResponseEntity<List<ClassMeetingInfoResponseDto>> getLiveList(
            @AuthenticationPrincipal LoginMember member, @PathVariable Long classId) {
        return ResponseEntity.ok(openviduService.getMeetingList(member.email(), classId));
    }

    @GetMapping("/room/{roomName}")
    public ResponseEntity<Map<String, Object>> getRoomInfo(@PathVariable String roomName) {
        Map<String, Object> roomInfo = openviduService.getRoomInfo(roomName);

        if (roomInfo == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(roomInfo);
    }
}
