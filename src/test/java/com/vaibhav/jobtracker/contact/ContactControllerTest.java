package com.vaibhav.jobtracker.contact;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.config.SecurityConfig;
import com.vaibhav.jobtracker.contact.dto.ContactRequest;
import com.vaibhav.jobtracker.contact.dto.ContactResponse;
import com.vaibhav.jobtracker.contact.dto.ContactsSummaryResponse;
import com.vaibhav.jobtracker.contact.dto.ReferralStatusUpdateRequest;
import com.vaibhav.jobtracker.security.AppUserDetailsService;
import com.vaibhav.jobtracker.security.JwtService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ContactController.class)
@Import(SecurityConfig.class)
class ContactControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ContactService contactService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private AppUserDetailsService userDetailsService;

    private ContactResponse sample() {
        return new ContactResponse(
                5L, 10L, "Acme", "Java Developer", "Priya Sharma", "Acme",
                "Senior Engineer", "priya@example.com", null, "LinkedIn connection",
                ReferralStatus.ASKED, LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 30), null, Instant.now(), Instant.now());
    }

    @Test
    void unauthenticatedContactsRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/contacts")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void listReturnsContactsAndPipelineCounts() throws Exception {
        Map<ReferralStatus, Long> byStatus = new EnumMap<>(ReferralStatus.class);
        byStatus.put(ReferralStatus.ASKED, 1L);
        when(contactService.summary("vaibhav@example.com", null, null)).thenReturn(
                new ContactsSummaryResponse(List.of(sample()), byStatus, 0, 1, "note"));

        mockMvc.perform(get("/api/contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contacts[0].name").value("Priya Sharma"))
                .andExpect(jsonPath("$.contacts[0].referralStatus").value("ASKED"))
                .andExpect(jsonPath("$.contacts[0].applicationCompany").value("Acme"))
                .andExpect(jsonPath("$.byReferralStatus.ASKED").value(1))
                .andExpect(jsonPath("$.linkedToApplication").value(1));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void createValidatesNameAndEmail() throws Exception {
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void createReferralMoveAndDelete() throws Exception {
        when(contactService.create(eq("vaibhav@example.com"), any(ContactRequest.class)))
                .thenReturn(sample());
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Priya Sharma\",\"company\":\"Acme\","
                                + "\"referralStatus\":\"ASKED\",\"applicationId\":10}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5));

        when(contactService.updateReferralStatus(
                eq("vaibhav@example.com"), eq(5L), any(ReferralStatusUpdateRequest.class)))
                .thenReturn(sample());
        mockMvc.perform(patch("/api/contacts/5/referral-status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"referralStatus\":\"AGREED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/contacts/5")).andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void missingContactIs404() throws Exception {
        when(contactService.updateReferralStatus(
                eq("vaibhav@example.com"), eq(99L), any(ReferralStatusUpdateRequest.class)))
                .thenThrow(new ResourceNotFoundException("Contact 99 not found"));

        mockMvc.perform(patch("/api/contacts/99/referral-status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"referralStatus\":\"ASKED\"}"))
                .andExpect(status().isNotFound());
    }
}
