package com.example.foodbuddy.controllers;

import com.example.foodbuddy.filters.RequestIdFilter;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApiErrorController implements ErrorController {
    @RequestMapping("/error")
    public ProblemDetail error(HttpServletRequest request) {
        Integer code = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatusCode status = HttpStatusCode.valueOf(code == null ? 500 : code);
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setProperty("requestId", request.getAttribute(RequestIdFilter.ATTRIBUTE));
        if (status.is5xxServerError()) {
            problem.setDetail("An unexpected server error occurred.");
        } else if (status.value() == HttpStatus.UNAUTHORIZED.value()) {
            problem.setDetail("Sign in to access this resource.");
        } else if (status.value() == HttpStatus.FORBIDDEN.value()) {
            problem.setDetail("You do not have access to this resource.");
        } else {
            problem.setDetail(problem.getTitle());
        }
        return problem;
    }
}
