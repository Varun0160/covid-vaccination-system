package com.vaccine.service;

import com.vaccine.entity.PasswordResetToken;
import com.vaccine.entity.User;
import com.vaccine.enums.Role;
import com.vaccine.exception.BusinessRuleException;
import com.vaccine.repository.PasswordResetTokenRepository;
import com.vaccine.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class PasswordResetService {

    private static final String INVALID_LINK = "This reset link is invalid or has expired";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepo;
    private final PasswordResetTokenRepository tokenRepo;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final String baseUrl;
    private final long expiryMinutes;

    public PasswordResetService(UserRepository userRepo,
                                PasswordResetTokenRepository tokenRepo,
                                PasswordEncoder passwordEncoder,
                                MailService mailService,
                                @Value("${app.base-url}") String baseUrl,
                                @Value("${app.reset.expiry-minutes}") long expiryMinutes) {
        this.userRepo = userRepo;
        this.tokenRepo = tokenRepo;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.baseUrl = baseUrl;
        this.expiryMinutes = expiryMinutes;
    }

    /** Step 1: always returns normally, whether or not an email was actually sent. */
    @Transactional
    public void requestReset(String rawEmail, Role expectedRole) {
        String email = rawEmail.trim().toLowerCase();

        userRepo.findByEmail(email)
                .filter(u -> u.getRole() == expectedRole)      // the role fence
                .ifPresent(this::createTokenAndSendMail);
    }

    private void createTokenAndSendMail(User user) {
        tokenRepo.deleteByUserId(user.getId());                // only the newest link works

        String rawToken = newRandomToken();
        PasswordResetToken t = new PasswordResetToken();
        t.setUser(user);
        t.setTokenHash(sha256(rawToken));                      // store the hash, never the token
        t.setExpiresAt(LocalDateTime.now().plusMinutes(expiryMinutes));
        tokenRepo.save(t);

        String portal = user.getRole() == Role.ADMIN ? "admin" : "user";
        String link = baseUrl + "/reset-password.html?token=" + rawToken + "&portal=" + portal;
        mailService.sendResetEmail(user.getEmail(), user.getName(), link, expiryMinutes);
    }

    /** Step 2: returns the role so the frontend knows which login page to open. */
    @Transactional
    public Role resetPassword(String rawToken, String newPassword) {
        PasswordResetToken t = tokenRepo.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> new BusinessRuleException(INVALID_LINK));

        if (t.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessRuleException(INVALID_LINK);
        }

        User user = t.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepo.save(user);
        tokenRepo.deleteByUserId(user.getId());                // single use
        return user.getRole();
    }

    private static String newRandomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}