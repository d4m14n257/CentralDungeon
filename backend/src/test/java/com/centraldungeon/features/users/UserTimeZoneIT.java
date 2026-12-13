package com.centraldungeon.features.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.centraldungeon.common.security.JwtService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * The time zone a person chooses: saved by onboarding and by the profile edit, read back by
 * {@code GET /users/me}, and never part of a response about somebody else. Over HTTP with the real
 * filter chain, because the 400 code, the binding of the body and the shape of every response are
 * only visible there.
 */
@SpringBootTest
@Testcontainers
class UserTimeZoneIT {

    @Container
    static MySQLContainer mysql = new MySQLContainer("mysql:8.0");

    @DynamicPropertySource
    static void registerDatasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    private static final String ME = "/api/v1/users/me";

    /** A zone no other test fixture uses, so a leak into another response is unmistakable. */
    private static final String TOKYO = "Asia/Tokyo";

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void onboardingSavesTheTimeZoneAndMeReturnsIt() throws Exception {
        User user = newcomer();

        as(post(ME + "/onboarding"), user, body("Aria", "AR", TOKYO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeZone").value(TOKYO))
                .andExpect(jsonPath("$.needsOnboarding").value(false));

        assertThat(userRepository.findById(user.getId()).orElseThrow().getTimeZone()).isEqualTo(TOKYO);
        as(get(ME), user, null).andExpect(jsonPath("$.timeZone").value(TOKYO));
    }

    @Test
    void onboardingWithAnInvalidTimeZoneIsRefusedAndSavesNothing() throws Exception {
        User user = newcomer();

        for (String garbage : new String[] {"Mars/Olympus", "+02:00", "not a zone"}) {
            as(post(ME + "/onboarding"), user, body("Aria", "AR", garbage))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_TIME_ZONE"));
        }
        assertThat(userRepository.findById(user.getId()).orElseThrow().hasCompletedOnboarding()).isFalse();
    }

    @Test
    void onboardingWithoutATimeZoneIsABadRequest() throws Exception {
        User user = newcomer();

        as(post(ME + "/onboarding"), user, "{\"name\":\"Aria\",\"country\":\"AR\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        as(post(ME + "/onboarding"), user, body("Aria", "AR", "  "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theProfileEditChangesTheTimeZoneOrKeepsItWhenAbsent() throws Exception {
        User user = newcomer();
        as(post(ME + "/onboarding"), user, body("Aria", "AR", TOKYO)).andExpect(status().isOk());

        as(patch(ME), user, body("Aria", "AR", "America/Mexico_City"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeZone").value("America/Mexico_City"));
        as(patch(ME), user, "{\"name\":\"Aria 2\",\"country\":\"AR\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeZone").value("America/Mexico_City"));
        as(patch(ME), user, body("Aria", "AR", "Nowhere/Land"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_TIME_ZONE"));
        as(get(ME), user, null).andExpect(jsonPath("$.timeZone").value("America/Mexico_City"));
    }

    @Test
    void noResponseAboutSomebodyElseCarriesTheirTimeZone() throws Exception {
        User person = newcomer();
        as(post(ME + "/onboarding"), person, body("Aria", "AR", TOKYO)).andExpect(status().isOk());
        User admin = newcomer();
        as(post(ME + "/onboarding"), admin, body("Boss", "AR", "UTC")).andExpect(status().isOk());
        grantAdmin(admin);

        for (String path : new String[] {
            "/api/v1/users/" + person.getId() + "/profile",
            "/api/v1/admin/users/" + person.getId(),
            "/api/v1/admin/users",
            "/api/v1/users/search?q=" + person.getDiscordUsername()
        }) {
            String response = as(get(path), admin, null)
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(response).as(path).doesNotContain(TOKYO).doesNotContain("timeZone");
        }
    }

    private User newcomer() {
        String id = UUID.randomUUID().toString().replace("-", "");
        return userRepository.save(new User(id, "tz-" + id.substring(0, 12)));
    }

    private void grantAdmin(User user) {
        userRoleRepository.save(new UserRole(user, roleRepository.findByName(PlatformRole.ADMIN.roleName()).orElseThrow()));
        // The filter reads roles through a cached snapshot; the grant above bypassed the service.
        userService.evictAuthCache(user.getId());
    }

    private static String body(String name, String country, String timeZone) {
        return "{\"name\":\"" + name + "\",\"country\":\"" + country + "\",\"timeZone\":\"" + timeZone + "\"}";
    }

    private ResultActions as(MockHttpServletRequestBuilder request, User actor, String json) throws Exception {
        request.header("Authorization", "Bearer " + jwtService.issueAccessToken(actor.getId()));
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mockMvc.perform(request);
    }
}
