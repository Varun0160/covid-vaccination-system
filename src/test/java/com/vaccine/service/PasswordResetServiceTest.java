package com.vaccine.service;

import com.vaccine.entity.PasswordResetToken;
import com.vaccine.entity.User;
import com.vaccine.enums.Role;
import com.vaccine.exception.BusinessRuleException;
import com.vaccine.repository.PasswordResetTokenRepository;
import com.vaccine.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock UserRepository userRepo;
    @Mock PasswordResetTokenRepository tokenRepo;
    @Mock PasswordEncoder passwordEncoder;
    @Mock MailService mailService;

    PasswordResetService service;
    User ravi;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(userRepo, tokenRepo, passwordEncoder,
                mailService, "http://localhost:1010", 30);
        ravi = new User();
        ravi.setId(1L);
        ravi.setName("Ravi");
        ravi.setEmail("ravi@mail.com");
        ravi.setPassword("old-hash");
        ravi.setRole(Role.USER);
    }

    private PasswordResetToken tokenFor(String raw, LocalDateTime expiresAt) {
        PasswordResetToken t = new PasswordResetToken();
        t.setUser(ravi);
        t.setTokenHash(PasswordResetService.sha256(raw));
        t.setExpiresAt(expiresAt);
        when(tokenRepo.findByTokenHash(PasswordResetService.sha256(raw))).thenReturn(Optional.of(t));
        return t;
    }

    @Test
    void request_forKnownUser_storesHashedToken_andSendsLink() {
        when(userRepo.findByEmail("ravi@mail.com")).thenReturn(Optional.of(ravi));

        service.requestReset("  RAVI@mail.com ", Role.USER);

        ArgumentCaptor<PasswordResetToken> saved = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepo).save(saved.capture());
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendResetEmail(any(), any(), link.capture(), anyLong());

        String rawToken = link.getValue().split("token=")[1].split("&")[0];
        assertThat(link.getValue()).startsWith("http://localhost:1010/reset-password.html?token=");
        assertThat(saved.getValue().getTokenHash()).isEqualTo(PasswordResetService.sha256(rawToken));
        assertThat(saved.getValue().getTokenHash()).isNotEqualTo(rawToken);   // never stored raw
    }

    @Test
    void request_forUnknownEmail_sendsNothing_andDoesNotFail() {
        service.requestReset("nobody@mail.com", Role.USER);

        verify(mailService, never()).sendResetEmail(anyString(), anyString(), anyString(), anyLong());
        verify(tokenRepo, never()).save(any());
    }

    @Test
    void request_throughWrongPortal_sendsNothing() {
        when(userRepo.findByEmail("ravi@mail.com")).thenReturn(Optional.of(ravi));   // a USER

        service.requestReset("ravi@mail.com", Role.ADMIN);                            // admin portal

        verify(mailService, never()).sendResetEmail(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void reset_withValidToken_changesPassword_andDestroysTokens() {
        tokenFor("good-token", LocalDateTime.now().plusMinutes(10));
        when(passwordEncoder.encode("newpass123")).thenReturn("new-hash");

        Role role = service.resetPassword("good-token", "newpass123");

        assertThat(ravi.getPassword()).isEqualTo("new-hash");
        assertThat(role).isEqualTo(Role.USER);
        verify(tokenRepo).deleteByUserId(1L);
    }

    @Test
    void reset_withExpiredToken_isRejected() {
        tokenFor("old-token", LocalDateTime.now().minusMinutes(1));

        assertThatThrownBy(() -> service.resetPassword("old-token", "newpass123"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("invalid or has expired");
        assertThat(ravi.getPassword()).isEqualTo("old-hash");
    }

    @Test
    void reset_withUnknownToken_isRejected() {
        assertThatThrownBy(() -> service.resetPassword("made-up", "newpass123"))
                .isInstanceOf(BusinessRuleException.class);
        verify(userRepo, never()).save(any());
    }
}