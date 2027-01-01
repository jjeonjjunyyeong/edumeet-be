package com.edu.edumeet.homework.presentation;

import com.edu.edumeet.classroom.service.ClassAuthorization;
import com.edu.edumeet.homework.presentation.dto.AssignmentCreateDTO;
import com.edu.edumeet.homework.presentation.dto.AssignmentDTO;
import com.edu.edumeet.homework.presentation.dto.AssignmentRequest;
import com.edu.edumeet.member.domain.LoginMember;
import com.edu.edumeet.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Assignment", description = "과제 관리 API")
@RestController
@RequestMapping("/api/v1/class/{classId}/assignments")
@RequiredArgsConstructor
@Log4j2
public class AssignmentController {

    private final AssignmentService assignmentService;
    private final MemberService memberService;
    private final ClassAuthorization classAuthorization;

    @Operation(summary = "과제 생성", description = "새로운 과제를 생성합니다.")
    @PostMapping
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<Long> createAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Valid @RequestBody AssignmentRequest request,
            @AuthenticationPrincipal LoginMember member) {
        log.info("과제 생성 요청: classId={}, title={}", classId, request.title());

        Long assignmentId =
                assignmentService.createAssignment(
                        AssignmentCreateDTO.builder()
                                .title(request.title())
                                .description(request.description())
                                .createdByEmail(member.email())
                                .createdByName(
                                        memberService
                                                .getMemberById(member.memberId())
                                                .getNickname())
                                .attachmentFiles(request.attachmentFiles())
                                .build(),
                        classId);
        return ResponseEntity.status(HttpStatus.CREATED).body(assignmentId);
    }

    @Operation(
            summary = "과제 조회",
            description = "과제 ID로 과제 정보를 조회합니다. 제출현황은 방장에게는 전체, 학생에게는 본인 것만 포함합니다.")
    @GetMapping("/{id}")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<AssignmentDTO> getAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "과제 ID") @PathVariable Long id,
            @AuthenticationPrincipal LoginMember member) {
        log.debug("과제 조회 요청: classId={}, ID={}", classId, id);

        assignmentService.requireInClass(classId, id);

        AssignmentDTO assignment = assignmentService.getAssignmentWithAllDetails(id);
        if (!classAuthorization.isOwner(classId, member.memberId())) {
            assignment.keepStatusOf(member.email());
        }
        return ResponseEntity.ok(assignment);
    }

    @Operation(summary = "과제 삭제", description = "과제를 삭제합니다.")
    @DeleteMapping("/{id}")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<Void> deleteAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "과제 ID") @PathVariable Long id) {
        log.info("과제 삭제 요청: classId={}, ID={}", classId, id);

        assignmentService.requireInClass(classId, id);

        assignmentService.deleteAssignment(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "클래스별 과제 목록 조회",
            description = "특정 클래스의 모든 과제를 조회합니다. 로그인한 사용자의 제출 상태를 포함합니다.")
    @GetMapping
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<List<AssignmentDTO>> getAssignmentsByClassId(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @AuthenticationPrincipal LoginMember member) {
        log.debug("클래스별 과제 목록 조회 요청: classId={}", classId);

        List<AssignmentDTO> assignments =
                assignmentService.getAssignmentsByClassIdWithUserStatus(classId, member.email());
        if (!classAuthorization.isOwner(classId, member.memberId())) {
            assignments.forEach(assignment -> assignment.keepStatusOf(member.email()));
        }

        return ResponseEntity.ok(assignments);
    }

    @Operation(summary = "과제 복원", description = "삭제된 과제를 복원합니다.")
    @PatchMapping("/{id}/restore")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<String> restoreAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "과제 ID") @PathVariable Long id) {
        log.info("과제 복원 요청: classId={}, ID={}", classId, id);

        assignmentService.restoreAssignment(classId, id);
        return ResponseEntity.ok("과제가 성공적으로 복원되었습니다.");
    }
}
