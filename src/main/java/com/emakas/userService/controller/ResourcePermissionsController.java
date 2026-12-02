package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.cmdRunner.InitializeRootVariables;
import com.emakas.userService.dto.ResourcePermissionDto;
import com.emakas.userService.dto.Response;
import com.emakas.userService.mappers.ResourcePermissionDtoMapper;
import com.emakas.userService.model.ResourcePermission;
import com.emakas.userService.service.ResourcePermissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Collection;
import java.util.Optional;

@RestController
@RequestMapping("/api/resource-permissions")
@Tag(name = "ResourcePermissions")
public class ResourcePermissionsController {

    private final Logger logger = LoggerFactory.getLogger(InitializeRootVariables .class);

    private final ResourcePermissionService resourcePermissionService;
    private final ResourcePermissionDtoMapper mapper;

    public ResourcePermissionsController(ResourcePermissionService resourcePermissionService, ResourcePermissionDtoMapper mapper){
        this.resourcePermissionService = resourcePermissionService;
        this.mapper = mapper;
    }

    @Operation(
        summary = "Assign a resource permission",
        description = "Saves a permission for a user, team, or application on a resource and returns "
                + "the Location header. Requires global:write permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "201",
                    description = "Resource permission created",
                    headers = {@Header(name = "Location", description = "Redirect URL")}),
            @ApiResponse(responseCode = "400",
                    description = "Permission is invalid or could not be created"),
            @ApiResponse(responseCode = "500",
                    description = "Concurrent update failed")
        }
    )
    @PostMapping("assign")
    @PreAuthorize("hasPermission(#RSC_PERMISSIONS, 'global:write')")
    public ResponseEntity<Response<ResourcePermissionDto>> registerPermission(@RequestBody ResourcePermissionDto resourcePermissionDto) {
        ResourcePermission resourcePermission = mapper.toResourcePermission(resourcePermissionDto);
        try {
            Optional<ResourcePermission> newResourcePermission = resourcePermissionService.registerResourcePermission(resourcePermission);
            if (newResourcePermission.isEmpty())
                return ResponseEntity.badRequest().body(Response.of("Could not create permission."));
            URI resourceUri = ServletUriComponentsBuilder
                    .fromCurrentRequest()
                    .path("/{id}")
                    .buildAndExpand(resourcePermission.getId())
                    .toUri();
            return ResponseEntity.created(resourceUri).body(Response.of(mapper.toResourcePermissionDto(resourcePermission)));
        }
        catch (IllegalArgumentException illegalArgumentException){
            logger.error(illegalArgumentException.getLocalizedMessage());
            return ResponseEntity.badRequest().body(Response.of(illegalArgumentException.getMessage()));
        }
        catch (OptimisticLockingFailureException optimisticLockingFailureException){
            logger.error(optimisticLockingFailureException.getLocalizedMessage());
            return ResponseEntity.internalServerError().body(Response.of(optimisticLockingFailureException.getMessage()));
        }
    }

    @Operation(
        summary = "List all resource permissions",
        description = "Lists the system's resource permissions as DTOs. Requires global:read permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Resource permissions")
        }
    )
    @GetMapping("all")
    @PreAuthorize("hasPermission(#RSC_PERMISSIONS, 'global:read')")
    public ResponseEntity<Collection<ResourcePermissionDto>> getAllPermissions() {
        return ResponseEntity.ok(resourcePermissionService.getAll().parallelStream().map(mapper::toResourcePermissionDto).toList());
    }
}
