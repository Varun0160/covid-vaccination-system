package com.vaccine.security;

import com.vaccine.entity.User;
import com.vaccine.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234";   // 32+ characters

    private User admin() {
        User u = new User();
        u.setId(5L);
        u.setRole(Role.ADMIN);
        return u;
    }

    @Test
    void generatedToken_canBeParsed_andCarriesIdAndRole() {
        JwtUtil util = new JwtUtil(SECRET, 60_000);

        Claims claims = util.parse(util.generate(admin()));

        assertThat(claims.getSubject()).isEqualTo("5");
        assertThat(claims.get("role", String.class)).isEqualTo("ADMIN");
    }

    @Test
    void tamperedToken_isRejected() {
        JwtUtil util = new JwtUtil(SECRET, 60_000);
        String[] parts = util.generate(admin()).split("\\.");
        char first = parts[2].charAt(0);
        String badSignature = (first == 'A' ? 'B' : 'A') + parts[2].substring(1);

        String forged = parts[0] + "." + parts[1] + "." + badSignature;

        assertThatThrownBy(() -> util.parse(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredToken_isRejected() {
        JwtUtil util = new JwtUtil(SECRET, -1_000);   // already expired when created

        String token = util.generate(admin());

        assertThatThrownBy(() -> util.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherSecret_isRejected() {
        JwtUtil attacker = new JwtUtil("attacker-secret-attacker-secret-9999", 60_000);
        JwtUtil server = new JwtUtil(SECRET, 60_000);

        String forged = attacker.generate(admin());

        assertThatThrownBy(() -> server.parse(forged)).isInstanceOf(JwtException.class);
    }
}