package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.emakas.userService.dto.AuthorizeDto;
import com.emakas.userService.service.AuthorizeFlowService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping(path = "/oauth2")
@Tag(name = "OAuth2")
public class OAuth2Controller {

    private final AuthorizeFlowService authorizeFlowService;

    @Autowired
    public OAuth2Controller(AuthorizeFlowService authorizeFlowService) {
        this.authorizeFlowService = authorizeFlowService;
    }

    @Operation(
        summary = "Start or resume the OAuth 2.0 authorization flow",
        description = "On the initial request, checks the client and requested scopes, creates a login session, and redirects the browser "
                + "to the sign-in page. When the flow resumes with session_id, it issues an authorization code for the authenticated "
                + "user and sends code and state to the registered callback URL. Handled errors redirect the browser "
                + "to the error page.",
        responses = {
            @ApiResponse(responseCode = "302",
                    description = "Redirect to the sign-in page, registered callback URL, or error page",
                    headers = {@Header(name = "Location", description = "Redirect URL")},
                    content = @Content),
            @ApiResponse(responseCode = "400",
                    description = "Invalid UUID format",
                    content = @Content)
        }
    )
    @GetMapping("/authorize")
    public ResponseEntity<?> authorize(
            @Parameter(description = "Response type requested by the client. Use code for the authorization code flow.")
            @RequestParam(name = "response_type", required = false) String responseType,
            @Parameter(description = "Registered client UUID in the initial authorization request.")
            @RequestParam(name = "client_id", required = false) UUID clientId,
            @Parameter(description = "Callback URL supplied by the client. The redirect URL comes from the application's registration.")
            @RequestParam(name = "redirect_uri", required = false) String redirectUri,
            @Parameter(description = "Space-separated list of scopes required in the initial request.")
            @RequestParam(name = "scope", required = false) String scope,
            @Parameter(description = "Value that associates the OpenID Connect request with the ID token.")
            @RequestParam(name = "nonce", required = false) String nonce,
            @Parameter(description = "Value returned to the client in the callback.")
            @RequestParam(value = "state", required = false) String state,
            @Parameter(description = "PKCE challenge derived from code_verifier.")
            @RequestParam(name = "code_challenge", required = false) String codeChallenge,
            @Parameter(description = "Method used to derive the PKCE challenge.")
            @RequestParam(name = "code_challenge_method", required = false) String codeChallengeMethodString,
            @Parameter(description = "Server-generated session UUID used to resume the flow after sign-in.")
            @RequestParam(name = "session_id", required = false) UUID sessionId,
            HttpServletRequest request) {
        return authorizeFlowService.handleAuthorizationFlow(new AuthorizeDto(responseType, clientId, redirectUri, scope,
                nonce, state, codeChallenge, codeChallengeMethodString, sessionId, request));
    }
}
