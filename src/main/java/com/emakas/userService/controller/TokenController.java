package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.auth.JwtAuthentication;
import com.emakas.userService.dto.TokenIntrospectionDto;
import com.emakas.userService.dto.TokenIntrospectionRequestDto;
import com.emakas.userService.dto.TokenResponseDto;
import com.emakas.userService.permissionEvaluators.TokenPermissionEvaluator;
import com.emakas.userService.service.OauthFlowManager;
import com.emakas.userService.service.TokenService;
import com.emakas.userService.shared.enums.GrantType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(path = "/api/token")
@Tag(name = "Token")
public class TokenController {

    private final TokenService tokenService;
    private final OauthFlowManager oauthFlowManager;
    private final TokenPermissionEvaluator tokenPermissionEvaluator;

    public TokenController(TokenService tokenService, OauthFlowManager oauthFlowManager,
            TokenPermissionEvaluator tokenPermissionEvaluator) {
        this.tokenService = tokenService;
        this.oauthFlowManager = oauthFlowManager;
        this.tokenPermissionEvaluator = tokenPermissionEvaluator;
    }

    @Operation(
        summary = "Introspect a token",
        description = "Reads the token field from the form and returns an introspection DTO if the token can be decoded. "
                + "The current security chain allows public access to this endpoint.",
        requestBody = @RequestBody(required = true,
                content = @Content(mediaType = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
                        schema = @Schema(implementation = TokenIntrospectionRequestDto.class))),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Token details"),
            @ApiResponse(responseCode = "404",
                    description = "Token details were not found",
                    content = @Content)
        }
    )
    @PostMapping(value = "/introspect", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<TokenIntrospectionDto> introspection(
            @Parameter(hidden = true) @ModelAttribute TokenIntrospectionRequestDto tokenIntrospectionRequestDto) {
        return tokenService.introspect(tokenIntrospectionRequestDto.getToken()).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    // TODO: Use PreAuthorize annotation
    @Operation(
        summary = "Verify a JWT and optionally check a resource permission",
        description = "Checks the identity in the JWT. If both targetResource and requestedPermission are provided, "
                + "it also evaluates the resource permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "JWT or resource permission verified",
                    content = @Content),
            @ApiResponse(responseCode = "401",
                    description = "JWT verification or permission check failed",
                    content = @Content(mediaType = "text/plain"))
        }
    )
    @GetMapping("/verify")
    public ResponseEntity<?> authorizeToken(@RequestParam(required = false) String targetResource,
            @RequestParam(required = false) String requestedPermission) {
        SecurityContext securityContext = SecurityContextHolder.getContext();
        Authentication authentication = securityContext.getAuthentication();
        if (authentication instanceof JwtAuthentication jwtAuthentication) {
            boolean parametersAreNotNullOrEmpty = targetResource != null && !targetResource.isBlank()
                    && requestedPermission != null && !requestedPermission.isBlank();
            if (parametersAreNotNullOrEmpty) {
                if (tokenPermissionEvaluator.hasPermission(jwtAuthentication, targetResource, requestedPermission))
                    return ResponseEntity.ok().build();
                else
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Authorization Failed");
            }
            if (jwtAuthentication.isAuthenticated())
                return ResponseEntity.ok().build();
            else
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Authorization failed");

        } else
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Authentication must made by Jwt toekens");
    }

    @Operation(
        summary = "Request tokens using a grant",
        description = "Uses form fields according to grant_type. The authorization_code grant exchanges a code using PKCE or a client "
                + "secret and includes an ID token if openid was requested. The client_credentials grant issues a token "
                + "for the application. The refresh_token grant issues a new access token using an existing user refresh token.",
        requestBody = @RequestBody(required = true,
                content = @Content(mediaType = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
                        schema = @Schema(implementation = TokenGrantForm.class))),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Token response for the grant"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid grant request",
                    content = @Content),
            @ApiResponse(responseCode = "401",
                    description = "Client secret or callback validation failed",
                    content = @Content),
            @ApiResponse(responseCode = "403",
                    description = "Authorization code belongs to a different client",
                    content = @Content),
            @ApiResponse(responseCode = "404",
                    description = "Application, client, or valid authorization code was not found",
                    content = @Content)
        }
    )
    @PostMapping(value = "/", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<TokenResponseDto> getToken(
            @Parameter(hidden = true) @RequestParam("grant_type") String grantType,
            @Parameter(hidden = true) @RequestParam(name = "code", required = false) String code,
            @Parameter(hidden = true) @RequestParam(name = "client_id", required = false) UUID clientId,
            @Parameter(hidden = true) @RequestParam(name = "client_secret", required = false) String clientSecret,
            @Parameter(hidden = true) @RequestParam(name = "redirect_uri", required = false) String redirectUri,
            @Parameter(hidden = true) @RequestParam(name = "refresh_token", required = false) String refreshToken,
            @Parameter(hidden = true) @RequestParam(name = "code_verifier", required = false) String codeVerifier,
            @Parameter(hidden = true) @RequestParam(name = "scope", required = false) String[] scopes,
            @Parameter(hidden = true) @RequestParam(name = "aud", required = false) String[] audiences,
            HttpServletRequest request) {
        return switch (GrantType.getGrantType(grantType)) {
            case AUTHORIZATION_CODE ->
                oauthFlowManager.handleAuthorizationFlow(code, clientId, clientSecret, codeVerifier, redirectUri);
            case CLIENT_CREDENTIALS ->
                oauthFlowManager.handleClientCredentialsFlow(clientId, clientSecret, scopes, audiences);
            case REFRESH_TOKEN -> oauthFlowManager.handleRefreshTokenFlow(refreshToken, request);
            default -> ResponseEntity.badRequest().build();
        };
    }

    @Schema(name = "TokenGrantForm", requiredProperties = "grant_type")
    private record TokenGrantForm(
            @Schema(allowableValues = {"authorization_code", "client_credentials", "refresh_token"}, description = "authorization_code, client_credentials, or refresh_token.")
            String grant_type,
            @Schema(description = "Code received in the callback during the authorization_code flow.")
            String code,
            @Schema(description = "Client UUID used in the code exchange or client_credentials flow.")
            UUID client_id,
            @Schema(format = "password", description = "Secret used by a confidential client in the code exchange or client_credentials flow.")
            String client_secret,
            @Schema(description = "URL checked against the registered callback URL during a code exchange using a client secret.")
            String redirect_uri,
            @Schema(description = "User refresh token supplied with the refresh_token grant.")
            String refresh_token,
            @Schema(description = "Verifier supplied during a PKCE code exchange.")
            String code_verifier,
            @Schema(description = "Scopes requested in the client_credentials flow.")
            String[] scope,
            @Schema(description = "Audience values requested in the client_credentials flow.")
            String[] aud) {
    }
}
