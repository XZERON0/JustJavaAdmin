package com.reightvoid.jja.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.core.AdminModelService;
import com.reightvoid.jja.data.EntityDataService;
import com.reightvoid.jja.exception.AdminExceptionHandler;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.OpenAdminAccessPolicy;
import com.reightvoid.jja.security.local.FileLocalAdminRepository;
import com.reightvoid.jja.security.local.LocalAdmin;
import com.reightvoid.jja.security.local.LocalAdminAccessPolicy;
import com.reightvoid.jja.security.local.LocalAdminService;
import com.reightvoid.jja.security.local.LocalAuthenticationService;
import com.reightvoid.jja.security.local.LocalSessionCookies;

import jakarta.servlet.http.Cookie;

/**
 * HTTP-level behaviour (401 / 403 / 429 / cookies / CSRF) of the admin API.
 * Uses standalone MockMvc, so no application context or database is needed.
 */
class AdminSecurityApiTest {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private MockMvc mvcFor(AdminAccessPolicy policy, JjaProperties props,
            LocalAuthenticationService local, LocalSessionCookies cookies) {
        AdminController admin = new AdminController(
                mock(AdminModelService.class), mock(EntityDataService.class), policy, props);
        AdminAuthController authController = new AdminAuthController(props, policy, local, cookies, null);
        return MockMvcBuilders.standaloneSetup(admin, authController)
                .setControllerAdvice(new AdminExceptionHandler())
                .addPlaceholderValue("jja.base-path", "/admin")
                .build();
    }

    // ---- generic 401 / 403 mapping (what EXTERNAL mode produces) ----

    @Test
    void unauthenticatedPolicyAnswers401() throws Exception {
        MockMvc mvc = mvcFor((op, model) -> AdminAccessPolicy.Decision.UNAUTHENTICATED, new JjaProperties(), null, null);
        mvc.perform(get("/admin/api/models")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void forbiddenPolicyAnswers403() throws Exception {
        MockMvc mvc = mvcFor((op, model) -> AdminAccessPolicy.Decision.FORBIDDEN, new JjaProperties(), null, null);
        mvc.perform(get("/admin/api/models")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void statusEndpointIsPublicAndReportsExternalMode() throws Exception {
        MockMvc mvc = mvcFor((op, model) -> AdminAccessPolicy.Decision.UNAUTHENTICATED, new JjaProperties(), null, null);
        mvc.perform(get("/admin/api/auth/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("external"))
                .andExpect(jsonPath("$.loginRequired").value(false))
                .andExpect(jsonPath("$.authenticated").value(false));
    }

    @Test
    void loginEndpointDoesNotExistOutsideLocalMode() throws Exception {
        MockMvc mvc = mvcFor(new OpenAdminAccessPolicy(), new JjaProperties(), null, null);
        mvc.perform(post("/admin/api/auth/login").contentType(JSON).content("{\"username\":\"a\",\"password\":\"b\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void disabledModeLetsJjaChecksPassAndSaysSo() throws Exception {
        JjaProperties props = new JjaProperties();
        props.getSecurity().setMode(JjaProperties.Mode.DISABLED);
        MockMvc mvc = mvcFor(new OpenAdminAccessPolicy(), props, null, null);
        mvc.perform(get("/admin/api/info")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("disabled"));
    }

    // ---- LOCAL mode ----

    private static class Local {
        final MockMvc mvc;
        Local(AdminSecurityApiTest outer, Path dir) {
            JjaProperties props = new JjaProperties();
            props.getSecurity().setMode(JjaProperties.Mode.LOCAL);
            LocalAdminService admins = new LocalAdminService(
                    new FileLocalAdminRepository(dir.resolve("admins.tsv")), new BCryptPasswordEncoder(4));
            admins.create("admin", "correct-horse-1", LocalAdmin.Role.ADMIN);
            admins.create("viewer", "correct-horse-2", LocalAdmin.Role.VIEWER);
            LocalAuthenticationService auth = new LocalAuthenticationService(admins,
                    new LocalAuthenticationService.Settings(
                            java.time.Duration.ofMinutes(30), java.time.Duration.ofHours(12), 3, java.time.Duration.ofMinutes(5)));
            LocalSessionCookies cookies = new LocalSessionCookies("JJA_SESSION", "/admin", false);
            this.mvc = outer.mvcFor(new LocalAdminAccessPolicy(auth, cookies), props, auth, cookies);
        }
    }

    @TempDir Path dir;
    Local local;

    @BeforeEach
    void setUp() {
        local = new Local(this, dir);
    }

    private static String login(MockMvc mvc, String user, String pass, String ip) throws Exception {
        return mvc.perform(post("/admin/api/auth/login").contentType(JSON)
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}"))
                .andReturn().getResponse().getContentAsString();
    }

    private static MvcResult loginResult(MockMvc mvc, String user, String pass) throws Exception {
        return mvc.perform(post("/admin/api/auth/login").contentType(JSON)
                .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}")).andReturn();
    }

    private static String cookieValue(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        Matcher m = Pattern.compile("JJA_SESSION=([^;]+)").matcher(header == null ? "" : header);
        assertThat(m.find()).as("Set-Cookie: %s", header).isTrue();
        return m.group(1);
    }

    private static String csrf(MvcResult result) throws Exception {
        Matcher m = Pattern.compile("\"csrfToken\":\"([^\"]+)\"").matcher(result.getResponse().getContentAsString());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void protectedEndpointsReturn401WithoutLogin() throws Exception {
        local.mvc.perform(get("/admin/api/info")).andExpect(status().isUnauthorized());
        local.mvc.perform(get("/admin/api/models")).andExpect(status().isUnauthorized());
    }

    @Test
    void statusTellsTheUiToShowTheLoginScreen() throws Exception {
        local.mvc.perform(get("/admin/api/auth/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("local"))
                .andExpect(jsonPath("$.loginRequired").value(true))
                .andExpect(jsonPath("$.authenticated").value(false))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void wrongPasswordIs401AndSetsNoCookie() throws Exception {
        MvcResult result = loginResult(local.mvc, "admin", "wrong-password-1");
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
    }

    @Test
    void successfulLoginSetsAHardenedCookieAndOpensTheApi() throws Exception {
        MvcResult result = loginResult(local.mvc, "admin", "correct-horse-1");
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).contains("HttpOnly").contains("SameSite=Strict").contains("Path=/admin");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("correct-horse-1");

        Cookie session = new Cookie("JJA_SESSION", cookieValue(result));
        local.mvc.perform(get("/admin/api/info").cookie(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.user").value("admin"))
                .andExpect(jsonPath("$.mode").value("local"));
        local.mvc.perform(get("/admin/api/auth/status").cookie(session))
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void writesWithoutCsrfTokenAre403EvenForAnAdmin() throws Exception {
        MvcResult result = loginResult(local.mvc, "admin", "correct-horse-1");
        Cookie session = new Cookie("JJA_SESSION", cookieValue(result));
        local.mvc.perform(delete("/admin/api/models/x/records/1").cookie(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerCannotWriteEvenWithAValidCsrfToken() throws Exception {
        MvcResult result = loginResult(local.mvc, "viewer", "correct-horse-2");
        Cookie session = new Cookie("JJA_SESSION", cookieValue(result));
        local.mvc.perform(get("/admin/api/info").cookie(session)).andExpect(status().isOk());
        local.mvc.perform(delete("/admin/api/models/x/records/1").cookie(session)
                .header(LocalSessionCookies.CSRF_HEADER, csrf(result)))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutNeedsCsrfAndEndsTheSession() throws Exception {
        MvcResult result = loginResult(local.mvc, "admin", "correct-horse-1");
        Cookie session = new Cookie("JJA_SESSION", cookieValue(result));

        local.mvc.perform(post("/admin/api/auth/logout").cookie(session)).andExpect(status().isForbidden());
        local.mvc.perform(post("/admin/api/auth/logout").cookie(session)
                .header(LocalSessionCookies.CSRF_HEADER, csrf(result))).andExpect(status().isNoContent());
        local.mvc.perform(get("/admin/api/info").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void bruteForceIsAnswered429WithRetryAfter() throws Exception {
        for (int i = 0; i < 3; i++) {
            login(local.mvc, "admin", "wrong-password-" + i, "9.9.9.9");
        }
        local.mvc.perform(post("/admin/api/auth/login").contentType(JSON)
                .with(r -> { r.setRemoteAddr("9.9.9.9"); return r; })
                .content("{\"username\":\"admin\",\"password\":\"correct-horse-1\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void changingThePasswordEndsTheSession() throws Exception {
        MvcResult result = loginResult(local.mvc, "admin", "correct-horse-1");
        Cookie session = new Cookie("JJA_SESSION", cookieValue(result));
        local.mvc.perform(post("/admin/api/auth/change-password").cookie(session)
                .header(LocalSessionCookies.CSRF_HEADER, csrf(result)).contentType(JSON)
                .content("{\"currentPassword\":\"correct-horse-1\",\"newPassword\":\"brand-new-password-2\"}"))
                .andExpect(status().isNoContent());
        local.mvc.perform(get("/admin/api/info").cookie(session)).andExpect(status().isUnauthorized());
        assertThat(loginResult(local.mvc, "admin", "brand-new-password-2").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void loginRequiresJsonSoACrossSiteFormCannotPostIt() throws Exception {
        local.mvc.perform(post("/admin/api/auth/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", "admin").param("password", "correct-horse-1"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
