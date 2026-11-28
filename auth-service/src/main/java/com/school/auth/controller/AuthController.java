package com.school.auth.controller;

import com.school.auth.dto.AuthResponse;
import com.school.auth.dto.LoginRequest;
import com.school.auth.dto.MessageResponse;
import com.school.auth.dto.RegisterRequest;
import com.school.auth.dto.UserResponse;
import com.school.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    /** Public: register a FACULTY (or the first ADMIN). Another ADMIN requires an ADMIN token. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request, Authentication authentication) {
        return service.register(request, authentication);
    }

    /** Public: authenticate and receive a JWT. */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }

    /** Any authenticated user: details of the user owning the token. */
    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return service.getCurrentUser(authentication.getName());
    }

    /** ADMIN: list every user. */
    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> getAllUsers() {
        return service.getAllUsers();
    }

    /** ADMIN: get one user. */
    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse getUser(@PathVariable Long id) {
        return service.getUser(id);
    }

    /** ADMIN: delete a user (an admin cannot delete their own account). */
    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MessageResponse deleteUser(@PathVariable Long id, Authentication authentication) {
        service.deleteUser(id, authentication.getName());
        return MessageResponse.of("User with ID " + id + " deleted successfully");
    }
}
