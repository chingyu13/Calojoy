package com.caljoy.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.AvatarRequest;
import com.caljoy.dto.NutritionTargetResponse;
import com.caljoy.dto.ProfileRequest;
import com.caljoy.dto.ProfileResponse;
import com.caljoy.dto.UserRegistrationRequest;
import com.caljoy.dto.UserResponse;
import com.caljoy.dto.UserSearchResponse;
import com.caljoy.model.User;
import com.caljoy.service.UserService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/user")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public UserResponse getUser(@AuthenticationPrincipal User user) {
        return UserResponse.from(user);
    }

 
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createUser(@Valid @RequestBody UserRegistrationRequest request) {
        return UserResponse.from(userService.createUser(request));
    }

    @GetMapping("/search")
    public List<UserSearchResponse> searchUsers(
            @AuthenticationPrincipal User user,
            @NotBlank String query) {
        return userService.searchUsers(user.getId(), query);
    }

    @GetMapping("/profile")
    public ProfileResponse getProfile(@AuthenticationPrincipal User user) {
        return ProfileResponse.from(userService.getProfile(user.getId()));
    }

    // Target history, oldest first; a new row is added whenever the
    // nutrition inputs change
    @GetMapping("/nutrition-targets")
    public List<NutritionTargetResponse> getNutritionTargets(
            @AuthenticationPrincipal User user) {

        return userService.getNutritionTargets(user.getId())
            .stream()
            .map(NutritionTargetResponse::from)
            .toList();
    }

    // put since we are updating the profile
    @PutMapping("/profile")
    public ProfileResponse saveProfile(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ProfileRequest request) {
        return ProfileResponse.from(userService.saveProfile(user.getId(), request));
    }

    @PutMapping("/avatar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveAvatar(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody AvatarRequest request) {
        userService.saveAvatar(user.getId(), request.avatar());
    }

  
}
