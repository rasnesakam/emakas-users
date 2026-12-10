package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.dto.ResourceDto;
import com.emakas.userService.dto.Response;
import com.emakas.userService.mappers.ResourceDtoMapper;
import com.emakas.userService.model.Resource;
import com.emakas.userService.model.Tenant;
import com.emakas.userService.model.User;
import com.emakas.userService.service.ResourcePermissionService;
import com.emakas.userService.service.ResourceService;
import com.emakas.userService.shared.SecurityContextManager;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/resources")
@Tag(name = "Resources")
public class ResourcesController {

    private final SecurityContextManager securityContextManager;
    private final ResourceService resourceService;
    private final ResourcePermissionService resourcePermissionService;
    private final ResourceDtoMapper resourceDtoMapper;

    public ResourcesController(SecurityContextManager securityContextManager, ResourceService resourceService, ResourcePermissionService resourcePermissionService, ResourceDtoMapper resourceDtoMapper) {
        this.securityContextManager = securityContextManager;
        this.resourceService = resourceService;
        this.resourcePermissionService = resourcePermissionService;
        this.resourceDtoMapper = resourceDtoMapper;
    }

    @Operation(
        summary = "List resources accessible to the user",
        description = "Returns the distinct resources associated with the current user's permission records. Requires self:read permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Resources accessible to the user"),
            @ApiResponse(responseCode = "400",
                    description = "Current user was not found",
                    content = @Content)
        }
    )
    @GetMapping("available")
    @PreAuthorize("hasPermission(#RSC_RESOURCES, 'self:read')")
    public ResponseEntity<Collection<ResourceDto>> getAvailableResources() {
        Optional<User> userValue = securityContextManager.getCurrentUser();
        return userValue.map(user -> {
            Set<ResourceDto> resources = resourcePermissionService.getPermissionsByUser(user)
                    .stream()
                    .map(resourcePermission -> resourceDtoMapper.toResourceDto(resourcePermission.getResource())).collect(Collectors.toSet());
            return ResponseEntity.<Collection<ResourceDto>>ok(resources);
        }).orElse(ResponseEntity.badRequest().build());
    }

    @Operation(
        summary = "List all resources",
        description = "Returns registered resources as DTOs. Requires global:read permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Registered resources")
        }
    )
    @GetMapping("all")
    @PreAuthorize("hasPermission(#RSC_RESOURCES, 'global:read')")
    public ResponseEntity<Collection<ResourceDto>> getAllResources(){
        return ResponseEntity.ok(resourceService.getAll().parallelStream().map(resourceDtoMapper::toResourceDto).collect(Collectors.toList()));
    }

    @Operation(
        summary = "Save a resource",
        description = "Creates a resource under the current user's tenant or updates an existing resource. Requires self:write permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Saved resource"),
            @ApiResponse(responseCode = "401",
                    description = "Current user's tenant was not found"),
            @ApiResponse(responseCode = "404",
                    description = "Resource was not found")
        }
    )
    @PostMapping("save")
    @PreAuthorize("hasPermission(#RSC_RESOURCES, 'self:write')")
    public ResponseEntity<Response<ResourceDto>> save(@RequestBody ResourceDto resourceDto) {
        Resource resource;
        if (resourceDto.getId() == null) {
            Optional<Tenant> tenant = securityContextManager.getCurrentTenant();
            if (tenant.isEmpty()) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Response.of("Current user's tenant was not found"));
            }
            resource = resourceDtoMapper.toResource(resourceDto);
            resource.setTenant(tenant.get());
        } else {
            Optional<Resource> existingResource = resourceService.getById(resourceDto.getId());
            if (existingResource.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Response.of("Resource not found"));
            }
            resource = existingResource.get();
            resource.setName(resourceDto.getName());
            resource.setDescription(resourceDto.getDescription());
            resource.setUri(resourceDto.getUri());
        }
        Resource savedResource = resourceService.save(resource);
        return ResponseEntity.ok(Response.of(resourceDtoMapper.toResourceDto(savedResource)));
    }

    @Operation(
        summary = "Delete a resource",
        description = "Deletes the resource identified by resource_id and returns its DTO. Requires global:write permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Resource deleted"),
            @ApiResponse(responseCode = "404",
                    description = "Resource was not found")
        }
    )
    @DeleteMapping("delete")
    @PreAuthorize("hasPermission(#RSC_RESOURCES, 'global:write')")
    public ResponseEntity<Response<ResourceDto>> deleteResource(@RequestParam(name = "resource_id") UUID resourceId) {
        return resourceService.getById(resourceId).map(resource -> {
            resourceService.delete(resource);
            return ResponseEntity.ok(Response.of(resourceDtoMapper.toResourceDto(resource), "Resource deleted successfully"));
        }).orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Response.of("Resource not found")));
    }

    @Operation(
        summary = "Generate a resource secret",
        description = "Generates and returns a client secret for the resource identified by resource_id. Requires global:write permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Generated resource secret"),
            @ApiResponse(responseCode = "404",
                    description = "Resource was not found")
        }
    )
    @PostMapping("generate-secret")
    @PreAuthorize("hasPermission(#RSC_RESOURCES, 'global:write')")
    public ResponseEntity<Response<String>> generateResourceSecret(@RequestParam(name = "resource_id") UUID resourceId) {
        return resourceService.getById(resourceId).map(res -> {
            String resourceSecret = resourceService.generateResourceSecretKey(res);
            return ResponseEntity.ok(Response.of(resourceSecret, "Secret key generated"));
        }).orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Response.of("Application did not found")));
    }
}
