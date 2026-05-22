package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.request.CreateProjectRequest;
import com.att.tdp.issueflow.dto.request.UpdateProjectRequest;
import com.att.tdp.issueflow.dto.response.ProjectResponse;
import com.att.tdp.issueflow.entity.Project;
import com.att.tdp.issueflow.entity.Role;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.ProjectRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.ProjectService;
import com.att.tdp.issueflow.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private UserService userService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private ProjectService projectService;

    private User owner;
    private Project activeProject;
    private Project deletedProject;

    @BeforeEach
    void setUp() {
        owner = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.ADMIN).passwordHash("hashed")
                .build();

        activeProject = Project.builder()
                .id(1L).name("Alpha").description("First project").owner(owner).deleted(false)
                .build();

        deletedProject = Project.builder()
                .id(2L).name("Beta").description("Deleted project").owner(owner).deleted(true)
                .build();
    }

    @Test
    void getAllProjects_returnsOnlyActive() {
        when(projectRepository.findAllByDeletedFalse()).thenReturn(List.of(activeProject));

        List<ProjectResponse> result = projectService.getAllProjects();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("Alpha");
    }

    @Test
    void getProjectById_found_returnsProject() {
        when(projectRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeProject));

        ProjectResponse result = projectService.getProjectById(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getOwnerId()).isEqualTo(1L);
    }

    @Test
    void getProjectById_notFound_throwsResourceNotFoundException() {
        when(projectRepository.findByIdAndDeletedFalse(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.getProjectById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createProject_validOwner_savesAndReturns() {
        CreateProjectRequest request = new CreateProjectRequest();
        request.setName("Alpha");
        request.setDescription("First project");
        request.setOwnerId(1L);

        when(userService.findUserOrThrow(1L)).thenReturn(owner);
        when(projectRepository.save(any(Project.class))).thenReturn(activeProject);

        ProjectResponse result = projectService.createProject(request);

        assertThat(result.getName()).isEqualTo("Alpha");
        verify(projectRepository).save(any(Project.class));
    }

    @Test
    void createProject_invalidOwner_throwsResourceNotFoundException() {
        CreateProjectRequest request = new CreateProjectRequest();
        request.setName("Alpha");
        request.setOwnerId(99L);

        when(userService.findUserOrThrow(99L))
                .thenThrow(new ResourceNotFoundException("User not found with id: 99"));

        assertThatThrownBy(() -> projectService.createProject(request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateProject_updatesFields() {
        UpdateProjectRequest request = new UpdateProjectRequest();
        request.setName("Updated Name");

        when(projectRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeProject));
        when(projectRepository.save(any(Project.class))).thenReturn(activeProject);

        projectService.updateProject(1L, request);

        assertThat(activeProject.getName()).isEqualTo("Updated Name");
    }

    @Test
    void deleteProject_setsDeletedTrue() {
        when(projectRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeProject));

        projectService.deleteProject(1L);

        assertThat(activeProject.isDeleted()).isTrue();
        verify(projectRepository).save(activeProject);
    }

    @Test
    void getDeletedProjects_returnsOnlyDeleted() {
        when(projectRepository.findAllByDeletedTrue()).thenReturn(List.of(deletedProject));

        List<ProjectResponse> result = projectService.getDeletedProjects();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("Beta");
    }

    @Test
    void restoreProject_setsDeletedFalse() {
        when(projectRepository.findByIdAndDeletedTrue(2L)).thenReturn(Optional.of(deletedProject));
        when(projectRepository.save(any(Project.class))).thenReturn(deletedProject);

        projectService.restoreProject(2L);

        assertThat(deletedProject.isDeleted()).isFalse();
        verify(projectRepository).save(deletedProject);
    }

    @Test
    void restoreProject_notFound_throwsResourceNotFoundException() {
        when(projectRepository.findByIdAndDeletedTrue(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.restoreProject(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
