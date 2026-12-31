package com.edu.edumeet.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

@Component
@RequiredArgsConstructor
public class OAuth2StateCookieRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private static final String REGISTRATION_ID = "kakao";
    private static final String COOKIE_NAME = "oauth2_state";
    private static final Duration EXPIRATION = Duration.ofMinutes(5);

    private final ClientRegistrationRepository clientRegistrationRepository;

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, COOKIE_NAME);
        if (cookie == null
                || !cookie.getValue().equals(request.getParameter(OAuth2ParameterNames.STATE))) {
            return null;
        }

        ClientRegistration registration =
                clientRegistrationRepository.findByRegistrationId(REGISTRATION_ID);
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(registration.getProviderDetails().getAuthorizationUri())
                .clientId(registration.getClientId())
                .redirectUri(registration.getRedirectUri())
                .state(cookie.getValue())
                .attributes(
                        attributes ->
                                attributes.put(
                                        OAuth2ParameterNames.REGISTRATION_ID, REGISTRATION_ID))
                .build();
    }

    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        addCookie(request, response, authorizationRequest.getState(), EXPIRATION);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request, HttpServletResponse response) {
        OAuth2AuthorizationRequest authorizationRequest = loadAuthorizationRequest(request);
        addCookie(request, response, "", Duration.ZERO);
        return authorizationRequest;
    }

    private void addCookie(
            HttpServletRequest request,
            HttpServletResponse response,
            String value,
            Duration maxAge) {
        ResponseCookie cookie =
                ResponseCookie.from(COOKIE_NAME, value)
                        .httpOnly(true)
                        .secure(request.isSecure())
                        .sameSite("Lax")
                        .path("/login/oauth2/code")
                        .maxAge(maxAge)
                        .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
