package com.edu.edumeet.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ServiceKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final RequestMatcher SUMMARY_UPLOAD =
            PathPatternRequestMatcher.withDefaults()
                    .matcher(HttpMethod.POST, "/api/v1/meeting/summary/{classId}");

    private final byte[] serviceKey;

    public ServiceKeyAuthenticationFilter(
            @Value("${edumeet.summary.service-key}") String serviceKey) {
        // 빈 키를 두면 빈 헤더가 통과한다
        Assert.hasText(serviceKey, "edumeet.summary.service-key가 비어 있습니다.");
        this.serviceKey = serviceKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !SUMMARY_UPLOAD.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String key = request.getHeader("X-Service-Key");
        if (key != null
                && MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), serviceKey)) {
            SecurityContextHolder.setContext(
                    new SecurityContextImpl(
                            new PreAuthenticatedAuthenticationToken(
                                    "summary-service",
                                    null,
                                    AuthorityUtils.createAuthorityList("ROLE_SUMMARY_SERVICE"))));
        }
        filterChain.doFilter(request, response);
    }
}
