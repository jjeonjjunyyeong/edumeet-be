package com.edu.edumeet.exception;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "잘못된 요청입니다."),
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    KEYWORD_TOO_SHORT(HttpStatus.BAD_REQUEST, "검색어는 2자 이상이어야 합니다."),
    CANNOT_EVICT_OWNER(HttpStatus.BAD_REQUEST, "방장은 강제 퇴장할 수 없습니다."),
    UNSUPPORTED_IMAGE_TYPE(HttpStatus.BAD_REQUEST, "jpg, jpeg, png, gif, bmp, webp 파일만 올릴 수 있습니다."),
    REPLY_DEPTH_EXCEEDED(HttpStatus.BAD_REQUEST, "대댓글에는 댓글을 달 수 없습니다."),
    INVALID_CATEGORY_PARENT(HttpStatus.BAD_REQUEST, "자기 자신이나 하위 카테고리 아래로 옮길 수 없습니다."),
    SUMMARY_FILE_REQUIRED(HttpStatus.BAD_REQUEST, "Markdown이나 PDF 파일이 필요합니다."),
    UNSUPPORTED_SUMMARY_TYPE(HttpStatus.BAD_REQUEST, "Markdown이나 PDF 파일만 올릴 수 있습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 refresh 토큰입니다."),
    INVALID_OAUTH2_CODE(HttpStatus.UNAUTHORIZED, "유효하지 않은 로그인 코드입니다."),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 대상을 찾을 수 없습니다."),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    CLASS_NOT_FOUND(HttpStatus.NOT_FOUND, "클래스를 찾을 수 없습니다."),
    CLASS_MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "클래스에 없는 학생입니다."),
    INVITE_NOT_FOUND(HttpStatus.NOT_FOUND, "초대를 찾을 수 없습니다."),
    BOARD_NOT_FOUND(HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다."),
    CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "카테고리를 찾을 수 없습니다."),
    REPLY_NOT_FOUND(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."),
    ASSIGNMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "과제를 찾을 수 없습니다."),
    MEETING_NOT_FOUND(HttpStatus.NOT_FOUND, "강의를 찾을 수 없습니다."),
    MEETING_FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "강의 파일을 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "요청한 응답 형식을 지원하지 않습니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입한 이메일입니다."),
    INVITE_ALREADY_ANSWERED(HttpStatus.CONFLICT, "이미 응답한 초대입니다."),
    CATEGORY_HAS_CHILDREN(HttpStatus.CONFLICT, "하위 카테고리가 있어 삭제할 수 없습니다."),
    BOARD_NOT_DELETED(HttpStatus.CONFLICT, "삭제된 게시글이 아닙니다."),
    ASSIGNMENT_NOT_DELETED(HttpStatus.CONFLICT, "삭제된 과제가 아닙니다."),
    INVALID_BOARD_TYPE_CHANGE(HttpStatus.CONFLICT, "공지는 추천 게시글로 바꿀 수 없습니다."),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "요청 크기가 허용 범위를 넘었습니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 Content-Type입니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    public static ErrorCode from(HttpStatusCode status) {
        return Arrays.stream(values())
                .filter(errorCode -> errorCode.name().equals(errorCode.status.name()))
                .filter(errorCode -> errorCode.status.value() == status.value())
                .findFirst()
                .orElse(status.is4xxClientError() ? BAD_REQUEST : INTERNAL_SERVER_ERROR);
    }
}
