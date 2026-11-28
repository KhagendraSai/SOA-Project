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
import com.school.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SECRET = "EduPulseAcademy-PS031-Test-JWT-Secret-Key-For-Unit-Tests";

    @Mock
    private UserRepository repository;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final JwtService jwtService = new JwtService(SECRET, 3_600_000L);
    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(repository, encoder, jwtService);
    }

    private void stubSaveAssigningId() {
        when(repository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(1L);
            return user;
        });
    }

    @Test
    void registerFacultyStoresBCryptHashAndNormalisesFields() {
        when(repository.existsByUsername("prof.rao")).thenReturn(false);
        when(repository.existsByEmail("prof.rao@edupulse.edu")).thenReturn(false);
        stubSaveAssigningId();

        UserResponse response = authService.register(
                new RegisterRequest("prof.rao", "Prof.Rao@EduPulse.edu", "Faculty@123", "faculty"), null);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.role()).isEqualTo("FACULTY");
        assertThat(response.email()).isEqualTo("prof.rao@edupulse.edu");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(repository).save(captor.capture());
        String storedPassword = captor.getValue().getPassword();
        assertThat(storedPassword).isNotEqualTo("Faculty@123").startsWith("$2");
        assertThat(encoder.matches("Faculty@123", storedPassword)).isTrue();
    }

    @Test
    void registerDuplicateUsernameIsRejected() {
        when(repository.existsByUsername("admin")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("admin", "admin@edupulse.edu", "Admin@1234", "ADMIN"), null))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already exists");
        verify(repository, never()).save(any());
    }

    @Test
    void registerDuplicateEmailIsRejected() {
        when(repository.existsByUsername("newuser")).thenReturn(false);
        when(repository.existsByEmail("taken@edupulse.edu")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("newuser", "taken@edupulse.edu", "Faculty@123", "FACULTY"), null))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void firstAdminCanBeRegisteredWithoutToken() {
        when(repository.existsByUsername("admin")).thenReturn(false);
        when(repository.existsByEmail("admin@edupulse.edu")).thenReturn(false);
        when(repository.existsByRole(Role.ADMIN)).thenReturn(false);
        stubSaveAssigningId();

        UserResponse response = authService.register(
                new RegisterRequest("admin", "admin@edupulse.edu", "Admin@1234", "ADMIN"), null);

        assertThat(response.role()).isEqualTo("ADMIN");
    }

    @Test
    void secondAdminWithoutAdminTokenIsForbidden() {
        when(repository.existsByUsername("admin2")).thenReturn(false);
        when(repository.existsByEmail("admin2@edupulse.edu")).thenReturn(false);
        when(repository.existsByRole(Role.ADMIN)).thenReturn(true);
        Authentication faculty = new UsernamePasswordAuthenticationToken("prof", null,
                List.of(new SimpleGrantedAuthority("ROLE_FACULTY")));

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("admin2", "admin2@edupulse.edu", "Admin@1234", "ADMIN"), faculty))
                .isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void secondAdminCanBeCreatedByExistingAdmin() {
        when(repository.existsByUsername("admin2")).thenReturn(false);
        when(repository.existsByEmail("admin2@edupulse.edu")).thenReturn(false);
        when(repository.existsByRole(Role.ADMIN)).thenReturn(true);
        stubSaveAssigningId();
        Authentication admin = new UsernamePasswordAuthenticationToken("admin", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        UserResponse response = authService.register(
                new RegisterRequest("admin2", "admin2@edupulse.edu", "Admin@1234", "ADMIN"), admin);

        assertThat(response.role()).isEqualTo("ADMIN");
    }

    @Test
    void loginWithValidCredentialsReturnsJwtWithRole() {
        User user = new User("prof.rao", "prof.rao@edupulse.edu", encoder.encode("Faculty@123"), Role.FACULTY);
        when(repository.findByUsername("prof.rao")).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest("prof.rao", "Faculty@123"));

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.role()).isEqualTo("FACULTY");
        assertThat(response.expiresIn()).isEqualTo(3600L);
        assertThat(jwtService.extractUsername(response.token())).isEqualTo("prof.rao");
        assertThat(jwtService.extractRole(response.token())).isEqualTo("FACULTY");
    }

    @Test
    void loginWithWrongPasswordIsRejected() {
        User user = new User("prof.rao", "prof.rao@edupulse.edu", encoder.encode("Faculty@123"), Role.FACULTY);
        when(repository.findByUsername("prof.rao")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("prof.rao", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");
    }

    @Test
    void loginWithUnknownUserIsRejected() {
        when(repository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("ghost", "whatever123")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void adminCannotDeleteOwnAccount() {
        User admin = new User("admin", "admin@edupulse.edu", "hash", Role.ADMIN);
        admin.setId(5L);
        when(repository.findById(5L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> authService.deleteUser(5L, "admin")).isInstanceOf(BadRequestException.class);
        verify(repository, never()).delete(any());
    }
}
