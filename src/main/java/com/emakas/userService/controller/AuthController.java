package com.emakas.userService.controller;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import javax.security.auth.login.LoginException;

import com.emakas.userService.domain.auth.UserPrincipal;
import com.emakas.userService.dto.Response;
import com.emakas.userService.dto.UserWriteDto;
import com.emakas.userService.mappers.UserPrincipalMapper;
import com.emakas.userService.model.User;
import com.emakas.userService.service.TokenService;
import com.emakas.userService.service.UserService;
import com.emakas.userService.shared.Constants;
import com.emakas.userService.shared.SecurityContextManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth")
public class AuthController {

    private final UserService userService;
    private final AuthenticationManager authenticationManager;
    private final Logger logger = LoggerFactory.getLogger(AuthController.class);
    private final TokenService tokenService;
    private final UserPrincipalMapper userPrincipalMapper;
    private final SecurityContextManager securityContextManager;

    @Autowired
    public AuthController(UserService userService, AuthenticationManager authenticationManager,
            TokenService tokenService, UserPrincipalMapper userPrincipalMapper,
            SecurityContextManager securityContextManager) {
        this.userService = userService;
        this.authenticationManager = authenticationManager;
        this.tokenService = tokenService;
        this.userPrincipalMapper = userPrincipalMapper;
        this.securityContextManager = securityContextManager;
    }

    @Operation(summary = "Sign up by invitation", description = "Accepts user data and an invite-code. Returns 501 when a valid request reaches the handler.", security = @SecurityRequirement(name = "csrfHeader"), responses = {
            @ApiResponse(responseCode = "400", description = "Invitation code or request body is missing or invalid", content = @Content),
            @ApiResponse(responseCode = "403", description = "CSRF validation failed", content = @Content),
            @ApiResponse(responseCode = "501", description = "User registration is not implemented", content = @Content)
    })
    @PostMapping("/sign-up")
    @ResponseBody
    public ResponseEntity<Response<User>> createUser(@RequestBody UserWriteDto userDto,
            @Parameter(description = "Invitation code. The registration flow is not yet implemented.") @RequestParam(value = "invite-code") String inviteCode) {
        // TODO: Signing up feature will design again
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Operation(summary = "Sign in to a browser session", description = "Validates the username and password. On success, sets a Secure, HttpOnly, SameSite=Lax AUTH-TOKEN "
            + "cookie that expires after 10 minutes and redirects to /oauth2/authorize with session_id. "
            + "Invalid credentials redirect the browser to the sign-in page. The browser form can submit the CSRF token in the _csrf field.", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = MediaType.APPLICATION_FORM_URLENCODED_VALUE, schema = @Schema(implementation = SignInForm.class))), parameters = @Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, description = "Value of the XSRF-TOKEN cookie. Can be used in place of the _csrf form field."), responses = {
                    @ApiResponse(responseCode = "302", description = "Redirect based on the sign-in result", headers = {
                            @Header(name = "Location", description = "Redirect URL"),
                            @Header(name = "Set-Cookie", description = "AUTH-TOKEN cookie set on successful sign-in")
                    }, content = @Content),
                    @ApiResponse(responseCode = "400", description = "Required parameter is missing or session_id is not a valid UUID", content = @Content),
                    @ApiResponse(responseCode = "403", description = "CSRF validation failed", content = @Content)
            })
    @PostMapping("/sign-in")
    @ResponseBody
    public ResponseEntity<?> signIn(
            @Parameter(hidden = true) @RequestParam String username,
            @Parameter(hidden = true) @RequestParam String password,
            @Parameter(hidden = true) @RequestParam("session_id") UUID sessionId,
            HttpServletRequest request,
            HttpServletResponse response) {
        logger.info("User '{}' requested sign-in", username);
        URI redirectUri;
        try {
            Authentication authentication = authenticationManager
                    .authenticate(new UsernamePasswordAuthenticationToken(username, password));
            if (!authentication.isAuthenticated())
                throw new BadCredentialsException("");
            redirectUri = UriComponentsBuilder.fromUriString("/oauth2/authorize")
                    .queryParam("session_id", sessionId)
                    .build().toUri();
            Optional<User> authenticatedUser = userService.getByUserName(username);
            if (authenticatedUser.isEmpty())
                throw new UsernameNotFoundException("Could not proceed with that user. Please try again later.");
            User user = authenticatedUser.get();
            UserPrincipal userPrincipal = userPrincipalMapper.fromUser(user);
            String token = tokenService.createSignInToken(userPrincipal, request);
            ResponseCookie responseCookie = ResponseCookie.from(Constants.AUTH_COOKIE_PARAMETER, token)
                    .httpOnly(true)
                    .secure(true)
                    .path("/")
                    .maxAge(Duration.ofMinutes(10))
                    .sameSite("Lax")
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, responseCookie.toString());
        } catch (UsernameNotFoundException | BadCredentialsException | DisabledException exception) {
            logger.error(
                    String.format("User '%s' failed to login. Error message: %s", username, exception.getMessage()));
            redirectUri = UriComponentsBuilder.fromUriString("/page/auth/login")
                    .queryParam("error", exception.getMessage())
                    .queryParam("session_id", sessionId)
                    .build()
                    .toUri();
        }
        return ResponseEntity.status(HttpStatus.FOUND).header("Location", redirectUri.toString()).build();
    }

    @Operation(summary = "Sign out of the browser session",
            security = @SecurityRequirement(name = "csrfHeader"),
            responses = {
                    @ApiResponse(responseCode = "204", description = "Browser session ended"),
                    @ApiResponse(responseCode = "403", description = "CSRF validation failed")
            })
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody LogoutRequest tokens,
            @CookieValue(name = Constants.AUTH_COOKIE_PARAMETER, required = false) String signInToken,
            HttpServletRequest request) {
        tokenService.revokeTokens(tokens.accessToken(), tokens.refreshToken(), signInToken);
        HttpSession session = request.getSession(false);
        if (session != null)
            session.invalidate();

        ResponseCookie expiredCookie = ResponseCookie.from(Constants.AUTH_COOKIE_PARAMETER, "")
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge(Duration.ZERO)
                .sameSite("Lax")
                .build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, expiredCookie.toString()).build();
    }

    public record LogoutRequest(String accessToken, String refreshToken) {
    }

    @Operation(summary = "Delete a user by UUID", description = "Finds the user by UUID, deletes the user, and returns the deleted record. The current security chain "
            + "requires CSRF validation for this endpoint and allows requests without a session.", security = @SecurityRequirement(name = "csrfHeader"), responses = {
                    @ApiResponse(responseCode = "200", description = "User deleted"),
                    @ApiResponse(responseCode = "404", description = "User was not found", content = @Content),
                    @ApiResponse(responseCode = "403", description = "CSRF validation failed", content = @Content)
            })
    @DeleteMapping("/delete")
    @ResponseBody
    public ResponseEntity<Response<User>> deleteUser() {
        Optional<User> user = securityContextManager.getCurrentUser();
        if (user.isEmpty())
            return ResponseEntity.notFound().build();
        userService.delete(user.get());
        return ResponseEntity.ok(Response.of(user.get(), "User deleted"));
    }

    @Schema(name = "SignInForm", requiredProperties = { "username", "password", "session_id" })
    private record SignInForm(
            String username,
            @Schema(format = "password") String password,
            @Schema(description = "OAuth authorization session UUID") UUID session_id,
            @Schema(description = "CSRF token supplied to the sign-in form") String _csrf) {
    }
}
