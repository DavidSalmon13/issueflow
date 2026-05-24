package com.att.tdp.issueflow.project;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.project.dto.CreateProjectRequest;
import com.att.tdp.issueflow.project.dto.ProjectResponse;
import com.att.tdp.issueflow.project.dto.UpdateProjectRequest;
import com.att.tdp.issueflow.security.SecurityUtils;
import com.att.tdp.issueflow.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserService userService;
    private final AuditLogService auditLogService;

    public ProjectResponse createProject(CreateProjectRequest request) {
        userService.findOrThrow(request.getOwnerId());
        Project project = Project.builder()
                .name(request.getName())
                .description(request.getDescription())
                .ownerId(request.getOwnerId())
                .build();
        ProjectResponse response = toResponse(projectRepository.save(project));
        auditLogService.log("PROJECT", response.getId(), "CREATE", SecurityUtils.currentUsername(), null, Map.of("name", response.getName()));
        return response;
    }

    public List<ProjectResponse> getAllProjects() {
        return projectRepository.findAllByDeletedAtIsNull().stream().map(this::toResponse).toList();
    }

    public ProjectResponse getProjectById(Long id) {
        return toResponse(findActiveOrThrow(id));
    }

    public ProjectResponse updateProject(Long id, UpdateProjectRequest request) {
        Project project = findActiveOrThrow(id);
        if (request.getName() != null) project.setName(request.getName());
        if (request.getDescription() != null) project.setDescription(request.getDescription());
        ProjectResponse response = toResponse(projectRepository.save(project));
        auditLogService.log("PROJECT", id, "UPDATE", SecurityUtils.currentUsername(), null, Map.of("name", response.getName()));
        return response;
    }

    public void deleteProject(Long id) {
        Project project = findActiveOrThrow(id);
        project.setDeletedAt(LocalDateTime.now());
        projectRepository.save(project);
        auditLogService.log("PROJECT", id, "DELETE", SecurityUtils.currentUsername(), null, Map.of());
    }

    public List<ProjectResponse> getDeletedProjects() {
        return projectRepository.findAllByDeletedAtIsNotNull().stream().map(this::toResponse).toList();
    }

    public ProjectResponse restoreProject(Long id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Project", id));
        project.setDeletedAt(null);
        return toResponse(projectRepository.save(project));
    }

    public Project findActiveOrThrow(Long id) {
        return projectRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new EntityNotFoundException("Project", id));
    }

    public ProjectResponse toResponse(Project project) {
        return ProjectResponse.builder()
                .id(project.getId())
                .name(project.getName())
                .description(project.getDescription())
                .ownerId(project.getOwnerId())
                .deletedAt(project.getDeletedAt())
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }
}
