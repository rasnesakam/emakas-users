package com.emakas.userService.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/")
@Tag(name = "Home")
public class HomeController {
    @Operation(
        summary = "Redirect to the home page",
        description = "Redirects the browser to /page/home.",
        responses = {
            @ApiResponse(responseCode = "302",
                    description = "Redirect to the admin UI",
                    headers = {@Header(name = "Location", description = "Redirect URL")},
                    content = @Content)
        }
    )
    @GetMapping("/")
    public String index(){
        return "redirect:/page/home";
    }
}
