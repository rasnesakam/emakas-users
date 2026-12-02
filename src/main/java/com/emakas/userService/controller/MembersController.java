package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.emakas.userService.dto.TeamReadDto;
import com.emakas.userService.dto.UserWriteDto;
import com.emakas.userService.mappers.TeamsDtoMapper;
import com.emakas.userService.mappers.UserDtoMapper;
import com.emakas.userService.model.Team;
import com.emakas.userService.model.User;
import com.emakas.userService.service.TeamService;
import com.emakas.userService.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/api/members")
@Tag(name = "Members")
public class MembersController {
    private final UserService userService;
    private final TeamService teamService;
    private final UserDtoMapper userDtoMapper;
    private final TeamsDtoMapper teamsDtoMapper;
    private static final Logger logger = LoggerFactory.getLogger(MembersController.class);


    @Autowired
    public MembersController(UserService userService, TeamService teamService, UserDtoMapper userDtoMapper, TeamsDtoMapper teamsDtoMapper) {
        this.userService = userService;
        this.teamService = teamService;
        this.userDtoMapper = userDtoMapper;
        this.teamsDtoMapper = teamsDtoMapper;
    }

    @PreAuthorize("hasPermission(#RSC_TEAM_MEMBERS, 'self:write')")
    @Operation(
        summary = "Add an existing user to a team",
        description = "Finds the team by team_uri and the user by userName in the request body, then saves the membership. "
                + "Requires self:write permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Team after the user was added"),
            @ApiResponse(responseCode = "404",
                    description = "Team or user was not found",
                    content = @Content)
        }
    )
    @PostMapping("/assign/{team_uri}")
    public ResponseEntity<TeamReadDto> assignMemberOwnTeam(@RequestBody UserWriteDto userWriteDto, @PathVariable("team_uri") String teamUri) {
        Optional<Team> intendedTeam = teamService.getByUri(teamUri);
        return intendedTeam.map(team -> {
            Optional<User> foundedUser = userService.getByUserName(userWriteDto.getUserName());
            return foundedUser.map(user -> {
                String returnMessage = String.format("User %s has assigned to team %s.", user.getUserName(), team.getName());
                logger.info(returnMessage);
                Team newTeam = teamService.addMemberToTeam(team, user);
                return ResponseEntity.ok(teamsDtoMapper.toTeamDto(newTeam));
            }).orElseGet(() -> ResponseEntity.notFound().build());
        }).orElse(ResponseEntity.notFound().build());
    }

    @PreAuthorize("hasPermission(#RSC_TEAM_MEMBERS, 'self:read')")
    @Operation(
        summary = "Get team details",
        description = "Looks up the team by team_uri and returns its DTO. Requires self:read permission.",
        security = @SecurityRequirement(name = "bearerAuth"),
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "Team details"),
            @ApiResponse(responseCode = "404",
                    description = "Team was not found",
                    content = @Content)
        }
    )
    @GetMapping("{team_uri}")
    public ResponseEntity<TeamReadDto> getTeam(@PathVariable("team_uri") String teamUri){
        Optional<Team> requestedTeam = teamService.getByUri(teamUri);
        return requestedTeam.map(team -> ResponseEntity.ok(teamsDtoMapper.toTeamDto(team)))
                .orElse(ResponseEntity.notFound().build());
    }
}
