package com.edu.edumeet.util;

import com.edu.edumeet.member.domain.CustomOauth2UserDetails;
import com.edu.edumeet.member.service.OAuth2CodeService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class CustomOAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private final OAuth2CodeService oauth2CodeService;

    @Value("${front.url2}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        try {
            Long memberId =
                    ((CustomOauth2UserDetails) authentication.getPrincipal()).getMember().getId();
            String code = oauth2CodeService.issue(memberId);

            log.info("OAuth2 로그인 성공 - memberId: {}", memberId);
            response.sendRedirect(frontendUrl + "/oauth2/success?code=" + code);
        } catch (Exception e) {
            log.error("OAuth2 성공 처리 중 오류 발생", e);
            response.sendRedirect(frontendUrl + "/login?error=oauth_failed");
        }
    }
}
