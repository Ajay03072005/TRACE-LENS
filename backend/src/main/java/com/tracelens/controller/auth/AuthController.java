package com.tracelens.controller.auth;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.request.auth.ForgotPasswordRequest;
import com.tracelens.request.auth.LoginRequest;
import com.tracelens.request.auth.LogoutRequest;
import com.tracelens.request.auth.RefreshTokenRequest;
import com.tracelens.request.auth.RegisterRequest;
import com.tracelens.request.auth.ResetPasswordRequest;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.auth.AuthResponse;
import com.tracelens.service.auth.AuthService;
import com.tracelens.service.auth.PasswordResetService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for registration, login, refresh token rotation, logout, and password recovery.
 */
@RestController
@RequestMapping(ApiConstants.AUTH_BASE_PATH)
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final AppProperties.Security.Cookie cookieConfig;

    public AuthController(
            AuthService authService,
            PasswordResetService passwordResetService,
            AppProperties appProperties
    ) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.cookieConfig = appProperties.security().cookie();
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        boolean includeBodyToken = shouldIncludeRefreshTokenInBody(httpRequest);
        AuthService.AuthResult result = authService.register(request, includeBodyToken);
        writeRefreshCookie(httpResponse, result.rawRefreshToken(), result.refreshMaxAgeSeconds());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Registration successful", result.response()));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        boolean includeBodyToken = shouldIncludeRefreshTokenInBody(httpRequest);
        String clientIp = resolveClientIp(httpRequest);
        AuthService.AuthResult result = authService.login(request, clientIp, includeBodyToken);
        writeRefreshCookie(httpResponse, result.rawRefreshToken(), result.refreshMaxAgeSeconds());
        return ResponseEntity.ok(ApiResponse.ok("Login successful", result.response()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @RequestBody(required = false) RefreshTokenRequest body,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String rawRefreshToken = resolveRefreshToken(httpRequest, body == null ? null : body.refreshToken());
        boolean includeBodyToken = shouldIncludeRefreshTokenInBody(httpRequest);
        AuthService.AuthResult result = authService.refresh(rawRefreshToken, includeBodyToken);
        writeRefreshCookie(httpResponse, result.rawRefreshToken(), result.refreshMaxAgeSeconds());
        return ResponseEntity.ok(ApiResponse.ok("Token refreshed", result.response()));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody(required = false) LogoutRequest body,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String rawRefreshToken = resolveRefreshToken(httpRequest, body == null ? null : body.refreshToken());
        authService.logout(rawRefreshToken);
        clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Logout successful", null));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        passwordResetService.requestReset(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "If an account with that email exists, password reset instructions have been sent.",
                null
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletResponse httpResponse
    ) {
        passwordResetService.resetPassword(request);
        clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Password reset successful", null));
    }

    private boolean shouldIncludeRefreshTokenInBody(HttpServletRequest request) {
        String transport = request.getHeader(ApiConstants.AUTH_TRANSPORT_HEADER);
        return !ApiConstants.COOKIE_TRANSPORT.equalsIgnoreCase(transport);
    }

    private String resolveRefreshToken(HttpServletRequest request, String bodyToken) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (cookieConfig.refreshCookieName().equals(cookie.getName())
                        && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        return bodyToken;
    }

    private void writeRefreshCookie(HttpServletResponse response, String rawToken, long maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(cookieConfig.refreshCookieName(), rawToken)
                .httpOnly(true)
                .secure(cookieConfig.secure())
                .sameSite(cookieConfig.sameSite())
                .path(ApiConstants.AUTH_BASE_PATH)
                .maxAge(maxAgeSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(cookieConfig.refreshCookieName(), "")
                .httpOnly(true)
                .secure(cookieConfig.secure())
                .sameSite(cookieConfig.sameSite())
                .path(ApiConstants.AUTH_BASE_PATH)
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
