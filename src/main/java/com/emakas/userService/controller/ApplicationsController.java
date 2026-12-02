package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.dto.ApplicationDto;
import com.emakas.userService.dto.Response;
import com.emakas.userService.mappers.ApplicationDtoMapper;
import com.emakas.userService.model.Application;
import com.emakas.userService.model.Tenant;
import com.emakas.userService.model.User;
import com.emakas.userService.service.ApplicationService;
import com.emakas.userService.shared.SecurityContextManager;
import com.emakas.userService.shared.TokenManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/apps")
@Tag(name = "Applications")
public class ApplicationsController {
    private final ApplicationService applicationService;
    private final ApplicationDtoMapper applicationDtoMapper;
    private final String appDomainName;
    private final TokenManager tokenManager;
    private final SecurityContextManager securityContextManager;

    @Autowired
    public ApplicationsController(ApplicationService applicationService, ApplicationDtoMapper applicationDtoMapper, @Value("${app.domain}") String appDomainName, TokenManager tokenManager, SecurityContextManager securityContextManager) {
        this.applicationService = applicationService;
        this.applicationDtoMapper = applicationDtoMapper;
        this.appDomainName = appDomainName;
        this.tokenManager = tokenManager;
        this.securityContextManager = securityContextManager;
    }

    @Operation(
        summary = "Register an application",
        description = "Registers the application under the current user's tenant. Requires self:write permission on the application resource.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Registered application"),
            @ApiResponse(responseCode = "401",
                    description = "User's tenant was not found")
        }
    )
    @PostMapping("register")
    @PreAuthorize("hasPermission(#RSC_APPS, 'self:write')")
    public ResponseEntity<Response<ApplicationDto>> createApplication(@RequestBody ApplicationDto applicationDto) {
        Optional<Tenant> usersTenant = securityContextManager.getCurrentTenant();
        if (usersTenant.isEmpty())
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Response.of("Unauthorized action. Please provide valid token"));
        Application app = applicationDtoMapper.toApplication(applicationDto);
        app.setTenant(usersTenant.get());
        app = applicationService.save(app);
        return ResponseEntity.ok(Response.of(applicationDtoMapper.toApplicationDto(app)));
    }

    @Operation(
        summary = "Generate a client secret",
        description = "Generates and returns a client secret for the application identified by client_id. Requires global:write permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Generated client secret"),
            @ApiResponse(responseCode = "404",
                    description = "Application was not found")
        }
    )
    @GetMapping("generate-secret")
    @PreAuthorize("hasPermission(#RSC_APPS, 'global:write')")
    public ResponseEntity<Response<String>> generateSecretKey(@RequestParam(name = "client_id") UUID clientId){
        Optional<Application> appValue = applicationService.getById(clientId);
        return appValue.map(application -> {
            String clientSecret = applicationService.generateClientSecret(application);
            return ResponseEntity.ok(Response.of(clientSecret, "Client secret generated. Please store it somewhere safe"));
        }).orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Response.of("Applicaion not found.")));
    }

    @Operation(
        summary = "Look up an application through the deletion route",
        description = "Looks up an application by id and returns its DTO if found. The current method only reads the application. "
                + "Requires self:delete permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Application found"),
            @ApiResponse(responseCode = "404",
                    description = "Application was not found",
                    content = @Content)
        }
    )
    @DeleteMapping("delete")
    @PreAuthorize("hasPermission(#RSC_APPS, 'self:delete')")
    public ResponseEntity<ApplicationDto> deleteApplication(@RequestParam(name = "id") UUID appId) {
        Optional<Application> application = applicationService.getById(appId);
        return application.map(app -> ResponseEntity.ok(applicationDtoMapper.toApplicationDto(app)))
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
        summary = "List tenant applications",
        description = "Lists applications registered under the current tenant. Requires self:read permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Tenant applications"),
            @ApiResponse(responseCode = "401",
                    description = "Current tenant was not found")
        }
    )
    @GetMapping("/")
    @PreAuthorize("hasPermission(#RSC_APPS, 'self:read')")
    public ResponseEntity<Collection<ApplicationDto>> getApplications() {
        Optional<Tenant> tenant = securityContextManager.getCurrentTenant();
        if (tenant.isEmpty())
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ArrayList<>());
        Collection<ApplicationDto> applicationDtos = applicationService.getAllByTenant(tenant.get()).stream().map(applicationDtoMapper::toApplicationDto).collect(Collectors.toSet());
        return ResponseEntity.ok(applicationDtos);
    }

    @Operation(
        summary = "Verify application details",
        description = "Looks up the application by client_id and compares its registered callback URL "
                + "with the URL-decoded redirect_uri.",
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Application with a matching callback URL"),
            @ApiResponse(responseCode = "404",
                    description = "Application was not found or the callback URL did not match",
                    content = @Content)
        }
    )
    @GetMapping("info")
    public ResponseEntity<ApplicationDto> getApplicationInfo(@RequestParam(name="client_id") UUID clientId, @RequestParam(name = "redirect_uri") String redirectUri) {
        String decodedUri = URLDecoder.decode(redirectUri, StandardCharsets.UTF_8);
        Optional<Application> applicationValue = applicationService.getById(clientId);
        return applicationValue.map(app -> {
            if (Objects.equals(app.getRedirectUri(), decodedUri))
                return ResponseEntity.ok(applicationDtoMapper.toApplicationDto(app));
            return ResponseEntity.notFound().<ApplicationDto>build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @Operation(
        summary = "Get the first-party application",
        description = "Finds the OAuth client for the admin UI using the URI configured in app.domain.",
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "First-party application"),
            @ApiResponse(responseCode = "404",
                    description = "Application was not found",
                    content = @Content)
        }
    )
    @GetMapping("self")
    public ResponseEntity<ApplicationDto> getSelfApplication() {
        Optional<Application> application = applicationService.getByUri(appDomainName);
        return application.map(value -> ResponseEntity.ok(applicationDtoMapper.toApplicationDto(value)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
