package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.request.LoginRequest;
import com.att.tdp.issueflow.dto.response.LoginResponse;
import com.att.tdp.issueflow.entity.Role;
import com.att.tdp.issueflow.entity.TokenDenylist;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.TokenDenylistRepository;
import com.att.tdp.issueflow.repository.UserRepository;
import com.att.tdp.issueflow.security.JwtUtil;
import com.att.tdp.issueflow.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private TokenDenylistRepository tokenDenylistRepository;
    @Mock private JwtUtil jwtUtil;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthService authService;

    private User sampleUser;

    @BeforeEach
    void setUp() {
        sampleUser = User.builder()
                .id(1L)
                .username("jdoe")
                .email("jdoe@example.com")
                .fullName("John Doe")
                .role(Role.DEVELOPER)
                .passwordHash("hashed")
                .build();
    }

    @Test
    void login_validCredentials_returnsToken() {
        LoginRequest request = new LoginRequest();
        request.setUsername("jdoe");
        request.setPassword("secret");

        when(userRepository.findByUsername("jdoe")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("secret", "hashed")).thenReturn(true);
        when(jwtUtil.generateToken("jdoe")).thenReturn("jwt-token");

        LoginResponse response = authService.login(request);

        assertThat(response.getAccessToken()).isEqualTo("jwt-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(3600);
    }

    @Test
    void login_wrongUsername_throwsBadCredentials() {
        LoginRequest request = new LoginRequest();
        request.setUsername("unknown");
        request.setPassword("secret");

        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_wrongPassword_throwsBadCredentials() {
        LoginRequest request = new LoginRequest();
        request.setUsername("jdoe");
        request.setPassword("wrong");

        when(userRepository.findByUsername("jdoe")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void logout_validToken_savesToDenylist() {
        String token = "valid.jwt.token";
        String authHeader = "Bearer " + token;

        when(jwtUtil.isTokenValid(token)).thenReturn(true);
        when(jwtUtil.extractExpiration(token)).thenReturn(new Date(System.currentTimeMillis() + 3600000));

        authService.logout(authHeader);

        verify(tokenDenylistRepository).save(any(TokenDenylist.class));
    }

    @Test
    void logout_invalidToken_doesNotSaveToDenylist() {
        String token = "invalid.jwt.token";
        String authHeader = "Bearer " + token;

        when(jwtUtil.isTokenValid(token)).thenReturn(false);

        authService.logout(authHeader);

        verify(tokenDenylistRepository, never()).save(any());
    }

    @Test
    void me_validToken_returnsUserResponse() {
        String token = "valid.jwt.token";
        String authHeader = "Bearer " + token;

        when(jwtUtil.extractUsername(token)).thenReturn("jdoe");
        when(userRepository.findByUsername("jdoe")).thenReturn(Optional.of(sampleUser));

        var response = authService.me(authHeader);

        assertThat(response.getUsername()).isEqualTo("jdoe");
    }

    @Test
    void me_userNotFound_throwsResourceNotFoundException() {
        String authHeader = "Bearer valid.jwt.token";

        when(jwtUtil.extractUsername("valid.jwt.token")).thenReturn("ghost");
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.me(authHeader))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
