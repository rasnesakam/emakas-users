package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/page")
@Tag(name = "Pages")
public class PagesController {

    @Operation(
        summary = "Serve the React application",
        description = "Forwards browser requests under /page to index.html. React Router handles nested routes.",
        responses = {
            @ApiResponse(responseCode = "200",
                    description = "HTML entry point for the React application",
                    content = @Content(mediaType = "text/html", schema = @Schema(type = "string")))
        }
    )
    @GetMapping(value = {"", "/", "/**"})
    public String login(@PathVariable(value = "path", required = false) String path){
        return "forward:/index.html";
    }
}
