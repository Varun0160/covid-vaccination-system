package com.vaccine.service;

import com.vaccine.dto.AuthResponse;
import com.vaccine.dto.LoginRequest;
import com.vaccine.dto.RegisterRequest;
import com.vaccine.dto.UserResponse;
import com.vaccine.entity.User;
import com.vaccine.enums.Role;
import com.vaccine.exception.BusinessRuleException;
import com.vaccine.exception.UnauthorizedException;
import com.vaccine.repository.UserRepository;
import com.vaccine.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepo;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtUtil jwtUtil;
    @InjectMocks AuthService authService;

    private User userWithRole(Role role) {
        User u = new User();
        u.setId(1L);
        u.setName("Ravi");
        u.setEmail("ravi@mail.com");
        u.setPassword("stored-hash");
        u.setRole(role);
        return u;
    }

    @Test
    void login_withCorrectCredentialsAndRole_returnsToken() {
        User u = userWithRole(Role.USER);
        when(userRepo.findByEmail("ravi@mail.com")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("pw123456", "stored-hash")).thenReturn(true);
        when(jwtUtil.generate(u)).thenReturn("the-token");

        AuthResponse res = authService.login(new LoginRequest("ravi@mail.com", "pw123456"), Role.USER);

        assertThat(res.token()).isEqualTo("the-token");
        assertThat(res.role()).isEqualTo(Role.USER);
    }

    @Test
    void userCannotLogInThroughAdminLogin() {
        User u = userWithRole(Role.USER);
        when(userRepo.findByEmail("ravi@mail.com")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("pw123456", "stored-hash")).thenReturn(true);   // password is right!

        assertThatThrownBy(() ->
                authService.login(new LoginRequest("ravi@mail.com", "pw123456"), Role.ADMIN))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void adminCannotLogInThroughUserLogin() {
        User u = userWithRole(Role.ADMIN);
        when(userRepo.findByEmail("ravi@mail.com")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("pw123456", "stored-hash")).thenReturn(true);

        assertThatThrownBy(() ->
                authService.login(new LoginRequest("ravi@mail.com", "pw123456"), Role.USER))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void wrongPassword_givesSameGenericMessage() {
        User u = userWithRole(Role.USER);
        when(userRepo.findByEmail("ravi@mail.com")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() ->
                authService.login(new LoginRequest("ravi@mail.com", "wrong"), Role.USER))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void unknownEmail_givesSameGenericMessage() {
        assertThatThrownBy(() ->
                authService.login(new LoginRequest("nobody@mail.com", "x"), Role.USER))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void register_alwaysCreatesUserRole_hashesPassword_andLowercasesEmail() {
        when(userRepo.existsByEmail("meera@mail.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse res = authService.register(
                new RegisterRequest("Meera", "  MEERA@mail.com ", "secret123", "9876543210", 28));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepo).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("HASHED");   // never the raw password
        assertThat(saved.getValue().getEmail()).isEqualTo("meera@mail.com");
        assertThat(res.role()).isEqualTo(Role.USER);
    }

    @Test
    void register_duplicateEmail_isRejected() {
        when(userRepo.existsByEmail("meera@mail.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Meera", "meera@mail.com", "secret123", "9876543210", 28)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already registered");
        verify(userRepo, never()).save(any());
    }
}