package com.edu.edumeet.classroom.controller;

import com.edu.edumeet.classroom.dto.request.ClassCreateRequestDto;
import com.edu.edumeet.classroom.dto.request.ClassStatusChangeRequestDto;
import com.edu.edumeet.classroom.dto.request.InviteStudentsRequestDto;
import com.edu.edumeet.classroom.dto.response.ClassCreateResponse;
import com.edu.edumeet.classroom.dto.response.ClassInfoResponseDto;
import com.edu.edumeet.classroom.dto.response.ClassMemberResponse;
import com.edu.edumeet.classroom.service.ClassService;
import com.edu.edumeet.member.domain.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/classroom")
@Log4j2
@RequiredArgsConstructor
public class ClassRoomController {
    private final ClassService classService;

    @Operation(
            summary = "클래스 생성",
            description = "JSON 형태로 클래스를 생성합니다. 미리 업로드된 썸네일 UUID를 포함할 수 있습니다.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "클래스 생성 성공"),
        @ApiResponse(responseCode = "400", description = "잘못된 요청"),
        @ApiResponse(responseCode = "401", description = "인증 실패"),
        @ApiResponse(responseCode = "500", description = "서버 오류")
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ClassCreateResponse> create(
            @AuthenticationPrincipal LoginMember member,
            @Valid @RequestBody ClassCreateRequestDto classCreateDto) {

        log.info(
                "클래스 생성 요청 - 제목: {}, 썸네일 UUID: {}",
                classCreateDto.getTitle(),
                classCreateDto.getThumbnailUuid());

        Long classId = classService.create(member.memberId(), classCreateDto);

        return ResponseEntity.status(HttpStatus.CREATED).body(new ClassCreateResponse(classId));
    }

    @Operation(summary = "내가 생성한 클래스 목록 조회", description = "로그인한 사용자가 생성한 클래스 목록을 조회합니다.")
    @GetMapping("")
    public ResponseEntity<List<ClassInfoResponseDto>> getMyClassList(
            @AuthenticationPrincipal LoginMember member) {
        return ResponseEntity.ok(classService.getMyClasses(member.memberId()));
    }

    @Operation(summary = "참여한 클래스 목록 조회", description = "로그인한 사용자가 참여한 클래스 목록을 조회합니다.")
    @GetMapping("/joined")
    public ResponseEntity<List<ClassInfoResponseDto>> getJoinedClasses(
            @AuthenticationPrincipal LoginMember member) {
        return ResponseEntity.ok(classService.getJoinedClasses(member.memberId()));
    }

    @Operation(summary = "클래스 상세 조회", description = "특정 클래스의 상세 정보를 조회합니다.")
    @GetMapping("/{classId}")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<ClassInfoResponseDto> getClassDetail(@PathVariable Long classId) {
        return ResponseEntity.ok(classService.getClassDetail(classId));
    }

    @Operation(summary = "클래스 삭제", description = "생성한 클래스를 삭제합니다.")
    @DeleteMapping("/{classId}")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<Void> deleteClass(@PathVariable Long classId) {
        classService.delete(classId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "학생 초대", description = "클래스에 학생들을 초대합니다.")
    @PostMapping("/{classId}/invite")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<Map<String, String>> inviteStudents(
            @PathVariable Long classId, @Valid @RequestBody InviteStudentsRequestDto request) {
        classService.inviteStudents(classId, request.getEmails());
        return ResponseEntity.ok().body(Map.of("message", "초대가 완료되었습니다."));
    }

    @Operation(summary = "초대 목록 조회", description = "받은 초대 목록을 조회합니다.")
    @GetMapping("/invite")
    public ResponseEntity<List<ClassInfoResponseDto>> getInviteList(
            @AuthenticationPrincipal LoginMember member) {
        return ResponseEntity.ok().body(classService.getInvitedClass(member.memberId()));
    }

    @Operation(summary = "초대 상태 변경", description = "받은 초대를 수락 또는 거절합니다.")
    @PatchMapping("/status")
    public ResponseEntity<Map<String, String>> changeStatus(
            @AuthenticationPrincipal LoginMember member,
            @RequestBody ClassStatusChangeRequestDto classStatusChangeRequestDto) {
        classService.changeStatus(member.memberId(), classStatusChangeRequestDto);
        return ResponseEntity.ok().body(Map.of("message", "상태 변경을 완료하였습니다."));
    }

    @Operation(summary = "클래스 멤버 조회", description = "클래스에 참여한 멤버들을 조회합니다.")
    @GetMapping("/{classId}/members")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<List<ClassMemberResponse>> getMembers(@PathVariable Long classId) {
        return ResponseEntity.ok().body(classService.getClassMembers(classId));
    }

    @Operation(summary = "학생 강제 퇴장", description = "클래스에서 학생을 강제로 퇴장시킵니다.")
    @DeleteMapping("/{classId}/members/{memberId}")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<Void> evict(
            @AuthenticationPrincipal LoginMember member,
            @PathVariable Long classId,
            @PathVariable Long memberId) {
        classService.evictStudent(member.memberId(), classId, memberId);
        return ResponseEntity.noContent().build();
    }
}
