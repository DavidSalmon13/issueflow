package com.att.tdp.issueflow.project;

import com.att.tdp.issueflow.audit.AuditLogRepository;
import com.att.tdp.issueflow.ticket.TicketRepository;
import com.att.tdp.issueflow.ticket.dependency.TicketDependencyRepository;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import com.att.tdp.issueflow.user.UserRole;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProjectControllerIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired ProjectRepository projectRepository;
    @Autowired TicketRepository ticketRepository;
    @Autowired TicketDependencyRepository dependencyRepository;
    @Autowired AuditLogRepository auditLogRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private String adminToken;
    private String devToken;
    private Long projectId;

    @BeforeEach
    void setup() throws Exception {
        dependencyRepository.deleteAll();
        ticketRepository.deleteAll();
        auditLogRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();

        // Create ADMIN user directly (POST /users always creates DEVELOPER)
        User adminUser = userRepository.save(User.builder()
                .username("adminuser")
                .email("admin@test.com")
                .fullName("Admin User")
                .role(UserRole.ADMIN)
                .password(passwordEncoder.encode("pass1234"))
                .build());
        Long adminId = adminUser.getId();

        // Register DEVELOPER user
        mockMvc.perform(post("/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"devuser","email":"dev@test.com","fullName":"Dev User",
                         "role":"DEVELOPER","password":"pass1234"}
                        """))
                .andExpect(status().isCreated());

        // Login both
        String adminLogin = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"adminuser","password":"pass1234"}
                        """))
                .andReturn().getResponse().getContentAsString();
        adminToken = objectMapper.readTree(adminLogin).get("token").asText();

        String devLogin = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"devuser","password":"pass1234"}
                        """))
                .andReturn().getResponse().getContentAsString();
        devToken = objectMapper.readTree(devLogin).get("token").asText();

        // Create a project
        String projectResp = mockMvc.perform(post("/projects")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test Project\",\"ownerId\":" + adminId + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        projectId = objectMapper.readTree(projectResp).get("id").asLong();
    }

    @Test
    void deleteProject_hidesFromGetAll() throws Exception {
        mockMvc.perform(delete("/projects/" + projectId)
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + projectId + ")]").doesNotExist());
    }

    @Test
    void getDeletedProjects_asAdmin_returns200() throws Exception {
        mockMvc.perform(delete("/projects/" + projectId)
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects/deleted")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void getDeletedProjects_asDeveloper_returns403() throws Exception {
        mockMvc.perform(get("/projects/deleted")
                .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void restoreProject_asAdmin_appearsInGetAll() throws Exception {
        mockMvc.perform(delete("/projects/" + projectId)
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/projects/" + projectId + "/restore")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/projects")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + projectId + ")]").exists());
    }

    @Test
    void restoreProject_asDeveloper_returns403() throws Exception {
        mockMvc.perform(delete("/projects/" + projectId)
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/projects/" + projectId + "/restore")
                .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());
    }
}
