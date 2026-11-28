package com.school.auth.service;

import com.school.auth.dto.AuthResponse;
import com.school.auth.dto.LoginRequest;
import com.school.auth.dto.RegisterRequest;
import com.school.auth.dto.UserResponse;
import com.school.auth.entity.Role;
import com.school.auth.entity.User;
import com.school.auth.exception.BadRequestException;
import com.school.auth.exception.DuplicateResourceException;
import com.school.auth.exception.InvalidCredentialsException;
import com.school.auth.exception.ResourceNotFoundException;
import com.school.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String INVALID_CREDENTIALS = "Invalid username or password";

    private final UserRepository repository;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;

    public AuthService(UserRepository repository, PasswordEncoder encoder, JwtService jwtService) {
        this.repository = repository;
        this.encoder = encoder;
        this.jwtService = jwtService;
    }

    /**
     * Registers a new user.
     * <ul>
     *     <li>FACULTY accounts can be registered by anyone.</li>
     *     <li>The very first ADMIN can be registered without a token (bootstrap).
     *     After that, only an authenticated ADMIN may create another ADMIN.</li>
     * </ul>
     */
    @Transactional
    public UserResponse register(RegisterRequest request, Authentication currentUser) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Role role = Role.valueOf(request.role().trim().toUpperCase(Locale.ROOT));

        if (repository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username '" + username + "' already exists");
        }
        if (repository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email '" + email + "' is already registered");
        }
        if (role == Role.ADMIN && repository.existsByRole(Role.ADMIN) && !isAdmin(currentUser)) {
            throw new AccessDeniedException("Only an authenticated ADMIN can register another ADMIN account");
        }

        User saved = repository.save(new User(username, email, encoder.encode(request.password()), role));
        log.info("Registered user '{}' with role {}", saved.getUsername(), saved.getRole());
        return UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = repository.findByUsername(request.username().trim())
                .orElseThrow(() -> new InvalidCredentialsException(INVALID_CREDENTIALS));

        if (!encoder.matches(request.password(), user.getPassword())) {
            throw new InvalidCredentialsException(INVALID_CREDENTIALS);
        }
        if (!user.isEnabled()) {
            throw new InvalidCredentialsException("User account is disabled");
        }

        String token = jwtService.generateToken(user.getUsername(), user.getRole().name());
        log.info("User '{}' logged in with role {}", user.getUsername(), user.getRole());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(),
                user.getUsername(), user.getRole().name());
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String username) {
        return repository.findByUsername(username)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User '" + username + "' not found"));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return repository.findAll().stream().map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(Long id) {
        return UserResponse.from(findUser(id));
    }

    @Transactional
    public void deleteUser(Long id, String requestedBy) {
        User user = findUser(id);
        if (user.getUsername().equals(requestedBy)) {
            throw new BadRequestException("You cannot delete your own account");
        }
        repository.delete(user);
        log.info("User '{}' deleted by '{}'", user.getUsername(), requestedBy);
    }

    private User findUser(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User with ID " + id + " not found"));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
