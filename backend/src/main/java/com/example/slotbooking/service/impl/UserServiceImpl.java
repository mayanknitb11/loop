package com.example.slotbooking.service.impl;

import com.example.slotbooking.dto.UserLoginRequest;
import com.example.slotbooking.dto.UserResponse;
import com.example.slotbooking.model.User;
import com.example.slotbooking.repository.UserRepository;
import com.example.slotbooking.service.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    public UserServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public UserResponse login(UserLoginRequest request) {
        String userName = request.userName().trim();
        User user = userRepository.findByUserName(userName).orElseGet(() -> createUser(userName));
        return new UserResponse(user.getId(), user.getUserName(), user.getName());
    }

    private User createUser(String userName) {
        try {
            User user = User.builder()
                    .userName(userName)
                    .name(userName)
                    .build();
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // another request created same username concurrently
            return userRepository.findByUserName(userName)
                    .orElseThrow(() -> e);
        }
    }
}
