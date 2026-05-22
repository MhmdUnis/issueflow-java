package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.request.CreateUserRequest;
import com.att.tdp.issueflow.dto.request.UpdateUserRequest;
import com.att.tdp.issueflow.dto.response.UserResponse;
import com.att.tdp.issueflow.entity.Role;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.ConflictException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.UserRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private UserService userService;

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
    void getAllUsers_returnsMappedList() {
        when(userRepository.findAll()).thenReturn(List.of(sampleUser));

        List<UserResponse> result = userService.getAllUsers();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getUsername()).isEqualTo("jdoe");
    }

    @Test
    void getUserById_found_returnsUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));

        UserResponse result = userService.getUserById(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getEmail()).isEqualTo("jdoe@example.com");
    }

    @Test
    void getUserById_notFound_throwsResourceNotFoundException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUserById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void createUser_success_returnsUserResponse() {
        CreateUserRequest request = new CreateUserRequest();
        request.setUsername("jdoe");
        request.setEmail("jdoe@example.com");
        request.setFullName("John Doe");
        request.setRole(Role.DEVELOPER);
        request.setPassword("secret");

        when(userRepository.existsByUsername("jdoe")).thenReturn(false);
        when(userRepository.existsByEmail("jdoe@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserResponse result = userService.createUser(request);

        assertThat(result.getUsername()).isEqualTo("jdoe");
        verify(passwordEncoder).encode("secret");
    }

    @Test
    void createUser_duplicateUsername_throwsConflictException() {
        CreateUserRequest request = new CreateUserRequest();
        request.setUsername("jdoe");
        request.setEmail("jdoe@example.com");
        request.setFullName("John Doe");
        request.setRole(Role.DEVELOPER);
        request.setPassword("secret");

        when(userRepository.existsByUsername("jdoe")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("jdoe");
    }

    @Test
    void createUser_duplicateEmail_throwsConflictException() {
        CreateUserRequest request = new CreateUserRequest();
        request.setUsername("jdoe");
        request.setEmail("jdoe@example.com");
        request.setFullName("John Doe");
        request.setRole(Role.DEVELOPER);
        request.setPassword("secret");

        when(userRepository.existsByUsername("jdoe")).thenReturn(false);
        when(userRepository.existsByEmail("jdoe@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("jdoe@example.com");
    }

    @Test
    void updateUser_updatesFieldsProvided() {
        UpdateUserRequest request = new UpdateUserRequest();
        request.setFullName("Jane Doe");
        request.setRole(Role.ADMIN);

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        userService.updateUser(1L, request);

        assertThat(sampleUser.getFullName()).isEqualTo("Jane Doe");
        assertThat(sampleUser.getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void deleteUser_notFound_throwsResourceNotFoundException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteUser(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteUser_success_callsRepository() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));

        userService.deleteUser(1L);

        verify(userRepository).deleteById(1L);
    }
}
