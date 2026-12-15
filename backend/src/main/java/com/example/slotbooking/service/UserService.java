package com.example.slotbooking.service;

import com.example.slotbooking.dto.UserLoginRequest;
import com.example.slotbooking.dto.UserResponse;

public interface UserService {
    UserResponse login(UserLoginRequest request);
}
