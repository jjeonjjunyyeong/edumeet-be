package com.edu.edumeet.exception;

import lombok.Getter;

@Getter
public class EduMeetException extends RuntimeException {
    private final ErrorCode errorCode;

    public EduMeetException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
