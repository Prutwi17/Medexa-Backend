package com.medexa.admin;

import com.medexa.user.AccountStatus;
import com.medexa.user.AuthProvider;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminUserControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void adminCanListEditSuspendAndReactivateUsersAndCannotSuspendSelf() throws Exception {
        String email = "managed.customer+" + System.nanoTime() + "@medexa.in";
        User target = userRepository.save(User.builder()
                .fullName("Riya Sharma")
                .email(email)
                .phoneNumber("+919800001122")
                .passwordHash(passwordEncoder.encode("CustomerPass#2026"))
                .role(UserRole.CUSTOMER)
                .accountStatus(AccountStatus.ACTIVE)
                .authProvider(AuthProvider.LOCAL)
                .emailVerified(true)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"omp27614@gmail.com\",\"password\":\"TestAdminPassword#2026\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String adminToken = loginJson.path("data").path("accessToken").asText();
        long adminId = loginJson.path("data").path("user").path("id").asLong();

        mockMvc.perform(get("/api/v1/admin/users")
                        .param("q", email)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(target.getId()))
                .andExpect(jsonPath("$.data[0].fullName").value("Riya Sharma"));

        String updatedEmail = "riya.updated+" + System.nanoTime() + "@medexa.in";
        mockMvc.perform(put("/api/v1/admin/users/" + target.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Riya Verma",
                                  "email": "%s",
                                  "phoneNumber": "+919811112233",
                                  "emailVerified": true,
                                  "reason": "Corrected spelling"
                                }
                                """.formatted(updatedEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Riya Verma"))
                .andExpect(jsonPath("$.data.email").value(updatedEmail))
                .andExpect(jsonPath("$.data.phoneNumber").value("+919811112233"));

        mockMvc.perform(patch("/api/v1/admin/users/" + target.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suspended\":true,\"reason\":\"Policy check\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountStatus").value("SUSPENDED"));

        assertThat(userRepository.findById(target.getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.SUSPENDED);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"CustomerPass#2026"}
                                """.formatted(updatedEmail)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/admin/users/" + target.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suspended\":false,\"reason\":\"Cleared\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountStatus").value("ACTIVE"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"CustomerPass#2026"}
                                """.formatted(updatedEmail)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/users/" + adminId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suspended\":true}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(put("/api/v1/admin/users/" + target.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Riya Verma",
                                  "email": "fake.user@medexa.local",
                                  "phoneNumber": "+919811112233",
                                  "emailVerified": true
                                }
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void registrationRejectsDemoAndDisposableEmails() throws Exception {
        for (String blockedEmail : new String[] {
                "arjun.mehta@medexa.local",
                "user@example.com",
                "smoke-test123@gmail.com",
                "demo@gmail.com",
                "someone@mailinator.com"
        }) {
            mockMvc.perform(post("/api/v1/auth/register/customer")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "fullName": "Real Check",
                                      "email": "%s",
                                      "phoneNumber": "+919800009999",
                                      "password": "StrongPass#2026"
                                    }
                                    """.formatted(blockedEmail)))
                    .andExpect(status().isUnprocessableEntity());
        }
    }
}
