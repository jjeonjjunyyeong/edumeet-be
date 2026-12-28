package com.edu.edumeet.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
@Slf4j
public class CustomRestAdvice extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    public ProblemDetail handleEduMeetException(EduMeetException e) {
        return problem(e.getErrorCode());
    }

    @ExceptionHandler
    public ProblemDetail handleAccessDenied(AccessDeniedException e) {
        return problem(ErrorCode.FORBIDDEN);
    }

    @ExceptionHandler
    public ProblemDetail handleBindException(BindException e) {
        return invalidInput(e.getBindingResult());
    }

    @ExceptionHandler
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException e) {
        log.error("제약 조건 위반", e);
        return problem(ErrorCode.INVALID_INPUT);
    }

    @ExceptionHandler
    public ProblemDetail handleUnexpected(Exception e) {
        log.error("처리하지 못한 예외", e);
        return problem(ErrorCode.INTERNAL_SERVER_ERROR);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return ResponseEntity.badRequest().body(invalidInput(e.getBindingResult()));
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            ErrorCode errorCode = ErrorCode.from(status);
            problem.setDetail(errorCode.getMessage());
            problem.setProperty("code", errorCode.name());
        }
        return super.createResponseEntity(body, headers, status, request);
    }

    private ProblemDetail invalidInput(BindingResult bindingResult) {
        ProblemDetail problem = problem(ErrorCode.INVALID_INPUT);
        problem.setProperty(
                "errors", bindingResult.getFieldErrors().stream().map(this::toMessage).toList());
        return problem;
    }

    private FieldMessage toMessage(FieldError error) {
        String message = error.isBindingFailure() ? "형식이 올바르지 않습니다." : error.getDefaultMessage();
        return new FieldMessage(error.getField(), message);
    }

    private ProblemDetail problem(ErrorCode errorCode) {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(errorCode.getStatus(), errorCode.getMessage());
        problem.setProperty("code", errorCode.name());
        return problem;
    }

    private record FieldMessage(String field, String message) {}
}
