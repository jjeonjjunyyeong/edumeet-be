package com.edu.edumeet.homework.presentation;

import com.edu.edumeet.homework.presentation.dto.AssignmentDTO;
import com.edu.edumeet.homework.presentation.dto.SubmissionCreateDTO;
import com.edu.edumeet.homework.presentation.dto.SubmissionRequest;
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

@Tag(name = "Submission", description = "제출물 관리 API")
@RestController
@RequestMapping("/api/v1/class/{classId}/submissions")
@RequiredArgsConstructor
@Log4j2
public class SubmissionController {

    private final SubmissionService submissionService;
    private final AssignmentService assignmentService;
    private final MemberService memberService;

    @Operation(summary = "과제 제출", description = "새로운 제출물을 제출합니다.")
    @PostMapping("/assignment/{assignmentId}")
    @PreAuthorize("@classAuthorization.isStudent(#classId, principal.memberId)")
    public ResponseEntity<Long> submitAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "과제 ID") @PathVariable Long assignmentId,
            @Valid @RequestBody SubmissionRequest request,
            @AuthenticationPrincipal LoginMember member) {

        log.info("과제 제출 요청: classId={}, assignmentId={}", classId, assignmentId);

        Long submissionId =
                submissionService.submitAssignment(
                        SubmissionCreateDTO.builder()
                                .assignmentId(assignmentId)
                                .classMemberEmail(member.email())
                                .classMemberName(
                                        memberService
                                                .getMemberById(member.memberId())
                                                .getNickname())
                                .content(request.content())
                                .attachmentFiles(
                                        request.attachmentFiles().stream()
                                                .map(
                                                        file ->
                                                                file.toBuilder()
                                                                        .uploadedBy(member.email())
                                                                        .build())
                                                .toList())
                                .build(),
                        classId);

        return ResponseEntity.status(HttpStatus.CREATED).body(submissionId);
    }

    @Operation(summary = "내 과제 상세 조회", description = "과제 상세 정보와 본인의 제출 상태를 조회합니다.")
    @GetMapping("/me/assignments/{assignmentId}")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<AssignmentDTO> getMyAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "과제 ID") @PathVariable Long assignmentId,
            @AuthenticationPrincipal LoginMember member) {
        return ResponseEntity.ok(assignmentOf(classId, assignmentId, member.email()));
    }

    @Operation(summary = "내 과제 목록 조회", description = "클래스의 과제 목록과 본인의 제출 상태를 조회합니다.")
    @GetMapping("/me/assignments")
    @PreAuthorize("@classAuthorization.isMember(#classId, principal.memberId)")
    public ResponseEntity<List<AssignmentDTO>> getMyAssignments(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @AuthenticationPrincipal LoginMember member) {
        return ResponseEntity.ok(assignmentsOf(classId, member.email()));
    }

    @Operation(summary = "학생의 과제 상세 조회", description = "방장이 과제 상세 정보와 특정 학생의 제출 상태를 조회합니다.")
    @GetMapping("/students/{memberId}/assignments/{assignmentId}")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<AssignmentDTO> getStudentAssignment(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "학생의 회원 ID") @PathVariable Long memberId,
            @Parameter(description = "과제 ID") @PathVariable Long assignmentId) {
        return ResponseEntity.ok(
                assignmentOf(
                        classId,
                        assignmentId,
                        assignmentService.getStudentEmail(classId, memberId)));
    }

    @Operation(summary = "학생의 과제 목록 조회", description = "방장이 과제 목록과 특정 학생의 제출 상태를 조회합니다.")
    @GetMapping("/students/{memberId}/assignments")
    @PreAuthorize("@classAuthorization.isOwner(#classId, principal.memberId)")
    public ResponseEntity<List<AssignmentDTO>> getStudentAssignments(
            @Parameter(description = "클래스 ID") @PathVariable Long classId,
            @Parameter(description = "학생의 회원 ID") @PathVariable Long memberId) {
        return ResponseEntity.ok(
                assignmentsOf(classId, assignmentService.getStudentEmail(classId, memberId)));
    }

    private AssignmentDTO assignmentOf(Long classId, Long assignmentId, String studentEmail) {
        assignmentService.requireInClass(classId, assignmentId);
        AssignmentDTO assignment = assignmentService.getAssignment(assignmentId);
        assignment.keepStatusOf(studentEmail);
        return assignment;
    }

    private List<AssignmentDTO> assignmentsOf(Long classId, String studentEmail) {
        List<AssignmentDTO> assignments = assignmentService.getAssignmentsByClassId(classId);
        assignments.forEach(assignment -> assignment.keepStatusOf(studentEmail));
        return assignments;
    }
}
