package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogRepository;
import com.att.tdp.issueflow.project.ProjectRepository;
import com.att.tdp.issueflow.ticket.dependency.TicketDependencyRepository;
import com.att.tdp.issueflow.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TicketControllerIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired ProjectRepository projectRepository;
    @Autowired TicketRepository ticketRepository;
    @Autowired TicketDependencyRepository dependencyRepository;
    @Autowired AuditLogRepository auditLogRepository;

    private String devToken;
    private Long projectId;
    private Long ticketId;

    @BeforeEach
    void setup() throws Exception {
        dependencyRepository.deleteAll();
        ticketRepository.deleteAll();
        auditLogRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();

        String userResp = mockMvc.perform(post("/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"devuser","email":"dev@test.com","fullName":"Dev User",
                         "role":"DEVELOPER","password":"pass1234"}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long userId = objectMapper.readTree(userResp).get("id").asLong();

        String loginResp = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"devuser","password":"pass1234"}
                        """))
                .andReturn().getResponse().getContentAsString();
        devToken = objectMapper.readTree(loginResp).get("token").asText();

        String projectResp = mockMvc.perform(post("/projects")
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test Project\",\"ownerId\":" + userId + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        projectId = objectMapper.readTree(projectResp).get("id").asLong();

        String ticketResp = mockMvc.perform(post("/tickets")
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Test Ticket\",\"status\":\"TODO\",\"priority\":\"LOW\",\"type\":\"BUG\",\"projectId\":" + projectId + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        ticketId = objectMapper.readTree(ticketResp).get("id").asLong();
    }

    private void patchOk(Long id, String body) throws Exception {
        mockMvc.perform(patch("/tickets/" + id)
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk());
    }

    @Test
    void fullLifecycle_createToInProgressToInReviewToDone() throws Exception {
        patchOk(ticketId, "{\"status\":\"IN_PROGRESS\"}");
        patchOk(ticketId, "{\"status\":\"IN_REVIEW\"}");

        mockMvc.perform(patch("/tickets/" + ticketId)
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));
    }

    @Test
    void backwardTransition_returns409() throws Exception {
        patchOk(ticketId, "{\"status\":\"IN_PROGRESS\"}");

        mockMvc.perform(patch("/tickets/" + ticketId)
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"TODO\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void updateDoneTicket_returns409() throws Exception {
        patchOk(ticketId, "{\"status\":\"IN_PROGRESS\"}");
        patchOk(ticketId, "{\"status\":\"IN_REVIEW\"}");
        patchOk(ticketId, "{\"status\":\"DONE\"}");

        mockMvc.perform(patch("/tickets/" + ticketId)
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Modified\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void optimisticLock_concurrentUpdate_secondReturns409() throws Exception {
        int[] statuses = new int[2];
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);

        for (int i = 0; i < 2; i++) {
            final int idx = i;
            new Thread(() -> {
                try {
                    startLatch.await();
                    statuses[idx] = mockMvc.perform(patch("/tickets/" + ticketId)
                            .header("Authorization", "Bearer " + devToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"concurrent update " + idx + "\"}"))
                            .andReturn().getResponse().getStatus();
                } catch (Exception e) {
                    statuses[idx] = 500;
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();
        doneLatch.await();

        List<Integer> results = List.of(statuses[0], statuses[1]);
        assertThat(results).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void transitionToDoneWithOpenBlocker_returns409() throws Exception {
        // Create a second ticket that acts as the blocker (stays at TODO)
        String blockerResp = mockMvc.perform(post("/tickets")
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Blocker\",\"status\":\"TODO\",\"priority\":\"LOW\",\"type\":\"BUG\",\"projectId\":" + projectId + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long blockerId = objectMapper.readTree(blockerResp).get("id").asLong();

        // Advance ticket A to IN_REVIEW
        patchOk(ticketId, "{\"status\":\"IN_PROGRESS\"}");
        patchOk(ticketId, "{\"status\":\"IN_REVIEW\"}");

        // Add dependency: ticketId is blocked by blockerId
        mockMvc.perform(post("/tickets/" + ticketId + "/dependencies")
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"blockedBy\":" + blockerId + "}"))
                .andExpect(status().isOk());

        // Attempt to transition to DONE — should fail because blocker is still TODO
        mockMvc.perform(patch("/tickets/" + ticketId)
                .header("Authorization", "Bearer " + devToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isConflict());
    }
}
