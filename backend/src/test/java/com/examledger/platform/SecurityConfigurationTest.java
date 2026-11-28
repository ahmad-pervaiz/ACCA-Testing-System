package com.examledger.platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

@WebMvcTest(SecurityConfigurationTest.ProbeController.class)
@Import({SecurityConfiguration.class, SecurityConfigurationTest.ProbeController.class})
class SecurityConfigurationTest {
    @Autowired MockMvc mvc;
    @RestController
    static class ProbeController {
        @GetMapping("/api/probe") String read() { return "ok"; }
        @PostMapping("/api/probe") String write() { return "ok"; }
        @GetMapping("/v3/api-docs/probe") String docs() { return "ok"; }
    }
    @Test void anonymousCannotReadPrivateApi() throws Exception {
        mvc.perform(get("/api/probe")).andExpect(status().isUnauthorized());
    }
    @Test void authenticatedWritesNeedCsrf() throws Exception {
        mvc.perform(post("/api/probe").with(user("student").roles("STUDENT")))
            .andExpect(status().isForbidden());
    }
    @Test void authenticatedCsrfRequestIsAccepted() throws Exception {
        mvc.perform(post("/api/probe").with(user("student").roles("STUDENT")).with(csrf()))
            .andExpect(status().isOk());
    }
    @Test void studentsCannotReadDocumentation() throws Exception {
        mvc.perform(get("/v3/api-docs/probe").with(user("student").roles("STUDENT")))
            .andExpect(status().isForbidden());
    }
    @Test void administratorCanReadDocumentation() throws Exception {
        mvc.perform(get("/v3/api-docs/probe").with(user("admin").roles("ADMIN")))
            .andExpect(status().isOk());
    }
}
