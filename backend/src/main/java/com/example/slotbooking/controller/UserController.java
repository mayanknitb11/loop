package com.example.slotbooking.controller;

import com.example.slotbooking.dto.ApiResponse;
import com.example.slotbooking.dto.UserLoginRequest;
import com.example.slotbooking.dto.UserResponse;
import com.example.slotbooking.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Simple username login")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/login")
    @Operation(summary = "Login with username (no password). Creates user if not exists.")
    public ApiResponse<UserResponse> login(@Valid @RequestBody UserLoginRequest request) {
        return ApiResponse.ok(userService.login(request));
    }
}
