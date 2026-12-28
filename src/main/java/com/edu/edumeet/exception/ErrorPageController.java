package com.edu.edumeet.exception;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ErrorPageController implements ErrorController {

    @RequestMapping("/error")
    public ProblemDetail error(HttpServletRequest request) {
        HttpStatusCode status =
                HttpStatusCode.valueOf(
                        (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE));
        ErrorCode errorCode = ErrorCode.from(status);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, errorCode.getMessage());
        problem.setInstance(
                URI.create((String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI)));
        problem.setProperty("code", errorCode.name());
        return problem;
    }
}
