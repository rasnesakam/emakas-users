package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.domain.auth.UserPrincipal;
import com.emakas.userService.dto.UserReadDto;
import com.emakas.userService.dto.UserWriteDto;
import com.emakas.userService.mappers.UserDtoMapper;
import com.emakas.userService.model.User;
import com.emakas.userService.service.UserService;
import com.emakas.userService.shared.enums.PrincipalType;
import com.emakas.userService.shared.enums.TokenType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@RestController
@RequestMapping("/api/user")
@Tag(name = "User")
public class UserController {
    private final UserService userService;

    @Autowired
    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal UserPrincipal principal,
                               @RequestBody PasswordChangeRequest request) {
        if (principal == null || principal.getUserId() == null
                || principal.getTokenType() != TokenType.ACCESS_TOKEN
                || principal.getPrincipalType() != PrincipalType.USER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        userService.changePassword(principal.getUserId(), request.currentPassword(), request.newPassword());
    }

    public record PasswordChangeRequest(String currentPassword, String newPassword) {}

    @Operation(
        summary = "Get the signed-in user's profile",
        description = "Looks up the profile using the username in the security context and returns a UserReadDto.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "User profile"),
            @ApiResponse(responseCode = "404",
                    description = "User was not found",
                    content = @Content)
        }
    )
    @GetMapping
    @RequestMapping("/profile")
    public ResponseEntity<UserReadDto> profile() {
        SecurityContext securityContext = SecurityContextHolder.getContext();
        Optional<User> user = userService.getByUserName(securityContext.getAuthentication().getName());
        if (user.isEmpty())
            return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
        UserReadDto userReadDto = UserDtoMapper.getInstance().userToUserReadDto(user.get());

        return new ResponseEntity<>(userReadDto, HttpStatus.OK);
    }

    @Operation(
        summary = "Update the signed-in user's profile",
        description = "Finds the user in the security context, applies the fields from the write DTO, and returns the updated profile.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Updated profile"),
            @ApiResponse(responseCode = "404",
                    description = "User was not found",
                    content = @Content)
        }
    )
    @PostMapping
    @RequestMapping("/profile/save")
    public ResponseEntity<UserReadDto> save(@RequestBody UserWriteDto userWriteDto) {
        SecurityContext securityContext = SecurityContextHolder.getContext();
        UserDtoMapper userDtoMapper = UserDtoMapper.getInstance();
        Optional<User> user = userService.getByUserName(securityContext.getAuthentication().getName());
        if (user.isEmpty())
            return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
        userDtoMapper.updateUserFromUserWriteDto(userWriteDto, user.get());
        userService.save(user.get());
        return new ResponseEntity<>(userDtoMapper.userToUserReadDto(user.get()), HttpStatus.OK);
    }
}
