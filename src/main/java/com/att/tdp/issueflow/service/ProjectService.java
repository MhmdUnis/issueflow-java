package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.request.CreateProjectRequest;
import com.att.tdp.issueflow.dto.request.UpdateProjectRequest;
import com.att.tdp.issueflow.dto.response.ProjectResponse;
import com.att.tdp.issueflow.entity.Project;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserService userService;
    private final AuditLogService auditLogService;

    public List<ProjectResponse> getAllProjects() {
        return projectRepository.findAllByDeletedFalse().stream()
                .map(ProjectResponse::from)
                .toList();
    }

    public ProjectResponse getProjectById(Long id) {
        return ProjectResponse.from(findActiveOrThrow(id));
    }

    public ProjectResponse createProject(CreateProjectRequest request) {
        User owner = userService.findUserOrThrow(request.getOwnerId());

        Project project = Project.builder()
                .name(request.getName())
                .description(request.getDescription())
                .owner(owner)
                .build();

        Project saved = projectRepository.save(project);
        auditLogService.log("PROJECT", saved.getId(), "CREATED", null);
        return ProjectResponse.from(saved);
    }

    public ProjectResponse updateProject(Long id, UpdateProjectRequest request) {
        Project project = findActiveOrThrow(id);

        if (request.getName() != null) {
            project.setName(request.getName());
        }
        if (request.getDescription() != null) {
            project.setDescription(request.getDescription());
        }

        ProjectResponse response = ProjectResponse.from(projectRepository.save(project));
        auditLogService.log("PROJECT", id, "UPDATED", null);
        return response;
    }

    public void deleteProject(Long id) {
        Project project = findActiveOrThrow(id);
        project.setDeleted(true);
        projectRepository.save(project);
        auditLogService.log("PROJECT", id, "DELETED", null);
    }

    public List<ProjectResponse> getDeletedProjects() {
        return projectRepository.findAllByDeletedTrue().stream()
                .map(ProjectResponse::from)
                .toList();
    }

    public ProjectResponse restoreProject(Long id) {
        Project project = projectRepository.findByIdAndDeletedTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Deleted project not found with id: " + id));
        project.setDeleted(false);
        ProjectResponse response = ProjectResponse.from(projectRepository.save(project));
        auditLogService.log("PROJECT", id, "RESTORED", null);
        return response;
    }

    public Project findActiveOrThrow(Long id) {
        return projectRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + id));
    }
}
