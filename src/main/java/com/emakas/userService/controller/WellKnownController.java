package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.dto.JwksDto;
import com.emakas.userService.dto.OpenIdConfigDto;
import com.emakas.userService.service.OidcDiscoveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/.well-known")
@Tag(name = "WellKnown")
public class WellKnownController {

    private static final Logger log = LoggerFactory.getLogger(WellKnownController.class);
    private final OidcDiscoveryService oidcDiscoveryService;

    public WellKnownController(OidcDiscoveryService oidcDiscoveryService) {
        this.oidcDiscoveryService = oidcDiscoveryService;
    }

    @Operation(
        summary = "Get the tenant's OIDC discovery document",
        description = "Returns the issuer and endpoint URLs, configured OIDC values, and "
                + "scopes derived from the resources of the tenant identified by UUID.",
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "OIDC discovery document")
        }
    )
    @GetMapping("/{tenant-id}/openid-configuration")
    public ResponseEntity<OpenIdConfigDto> getOpenIdConfiguration(@Parameter(description = "Tenant UUID.") @PathVariable("tenant-id") String tenantId) {
        log.info("OIDC configuration requested for tenant: {}", tenantId);
        OpenIdConfigDto config = oidcDiscoveryService.getConfigurationForTenant(tenantId);
        return ResponseEntity.ok(config);
    }

    @Operation(
        summary = "Get the RSA public signing key",
        description = "Publishes the configured RSA public key as a JWKS for RS256 signature verification.",
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "JSON Web Key Set"),
            @ApiResponse(responseCode = "500",
                    description = "The public key could not be read or the JWKS could not be generated",
                    content = @Content)
        }
    )
    @GetMapping("/jwks.json") // Baştaki slash standarda uygun hale getirildi
    public ResponseEntity<JwksDto> getJwks() {
        try {
            JwksDto jwks = oidcDiscoveryService.buildJwks();
            return ResponseEntity.ok(jwks);
        } catch (Exception e) {
            log.error("Failed to generate JWKS endpoint data", e);
            return ResponseEntity.internalServerError().build();
        }
    }
}