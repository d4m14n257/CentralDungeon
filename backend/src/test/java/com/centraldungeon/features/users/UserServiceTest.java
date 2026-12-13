package com.centraldungeon.features.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.centraldungeon.common.exception.ConflictException;
import com.centraldungeon.common.exception.NotFoundException;
import com.centraldungeon.features.tables.MasterRepository;
import com.centraldungeon.features.tables.MasterRowStatus;
import com.centraldungeon.common.exception.InvalidRequestException;
import com.centraldungeon.features.users.dto.CompleteOnboardingRequest;
import com.centraldungeon.features.users.dto.UpdateUserRequest;
import com.centraldungeon.features.users.dto.UserDetailResponse;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import com.centraldungeon.common.model.PageResponse;
import com.centraldungeon.features.users.dto.UserSummaryResponse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserRoleRepository userRoleRepository;

    @Mock
    private MasterRepository masterRepository;

    @Mock
    private UserMapper userMapper;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, roleRepository, userRoleRepository, masterRepository, userMapper);
    }

    @Test
    void refreshesTheUsernameOfAnExistingUser() {
        User existing = persistedUser("user-1", "discord-1", "OldName");
        when(userRepository.findByDiscordId("discord-1")).thenReturn(Optional.of(existing));

        User result = userService.findOrCreateByDiscordId("discord-1", "NewName");

        assertThat(result.getDiscordUsername()).isEqualTo("NewName");
        verify(roleRepository, never()).findByName(any());
    }

    @Test
    void createsANewUserWithThePlayerRole() {
        when(userRepository.findByDiscordId("discord-2")).thenReturn(Optional.empty());
        User saved = persistedUser("user-2", "discord-2", "NewPlayer");
        when(userRepository.save(any(User.class))).thenReturn(saved);
        Role playerRole = new Role("Player", null);
        ReflectionTestUtils.setField(playerRole, "id", "role-player");
        when(roleRepository.findByName("Player")).thenReturn(Optional.of(playerRole));

        User result = userService.findOrCreateByDiscordId("discord-2", "NewPlayer");

        assertThat(result.getId()).isEqualTo("user-2");
        verify(userRoleRepository).save(any(UserRole.class));
    }

    @Test
    void blowsUpLoudlyIfThePlayerRoleIsMissingFromTheSeed() {
        when(userRepository.findByDiscordId("discord-3")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenReturn(persistedUser("user-3", "discord-3", "X"));
        when(roleRepository.findByName("Player")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findOrCreateByDiscordId("discord-3", "X")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void throwsNotFoundForAnUnknownUser() {
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getById("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void completesOnboardingBySettingNameAndCountry() {
        User user = persistedUser("user-4", "discord-4", "X");
        when(userRepository.findById("user-4")).thenReturn(Optional.of(user));
        when(userRoleRepository.findActiveRoleNames("user-4")).thenReturn(Set.of("Player"));
        when(masterRepository.existsByUser_IdAndStatus("user-4", MasterRowStatus.Created)).thenReturn(false);
        when(userMapper.toDetailResponse(user, Set.of("Player"), false))
                .thenReturn(new UserDetailResponse("user-4", "Onboarded Name", "AR", "America/Mexico_City", false, Set.of("Player"), false));

        UserDetailResponse response = userService.completeOnboarding("user-4", new CompleteOnboardingRequest("Onboarded Name", "AR", "America/Mexico_City"));

        assertThat(user.getName()).isEqualTo("Onboarded Name");
        assertThat(user.getCountry()).isEqualTo("AR");
        assertThat(user.getTimeZone()).isEqualTo("America/Mexico_City");
        assertThat(response.needsOnboarding()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "Mars/Olympus", "+02:00", "GMT+2", "../etc/passwd", "america/mexico_city"})
    void aTimeZoneThatIsNotAnIanaRegionIdIsRefusedAndNothingIsWritten(String timeZone) {
        User user = persistedUser("user-9", "discord-9", "X");
        when(userRepository.findById("user-9")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.completeOnboarding("user-9", new CompleteOnboardingRequest("N", "AR", timeZone)))
                .isInstanceOfSatisfying(InvalidRequestException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo("INVALID_TIME_ZONE"));
        assertThat(user.getName()).isNull();
        assertThat(user.getTimeZone()).isNull();
    }

    @Test
    void theProfileEditSavesAValidTimeZoneAndKeepsTheCurrentOneWhenNoneIsSent() {
        User user = persistedUser("user-10", "discord-10", "X");
        user.setName("Old");
        user.setCountry("AR");
        user.setTimeZone("UTC");
        when(userRepository.findById("user-10")).thenReturn(Optional.of(user));

        userService.updateProfile("user-10", new UpdateUserRequest("Old", "AR", "Asia/Tokyo"));
        assertThat(user.getTimeZone()).isEqualTo("Asia/Tokyo");

        userService.updateProfile("user-10", new UpdateUserRequest("Old", "AR", null));
        assertThat(user.getTimeZone()).isEqualTo("Asia/Tokyo");
    }

    @Test
    void theProfileEditRefusesAnInvalidTimeZone() {
        User user = persistedUser("user-11", "discord-11", "X");
        user.setName("Old");
        user.setCountry("AR");
        user.setTimeZone("UTC");
        when(userRepository.findById("user-11")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateProfile("user-11", new UpdateUserRequest("New", "CL", "Nowhere/Land")))
                .isInstanceOfSatisfying(InvalidRequestException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo("INVALID_TIME_ZONE"));
        assertThat(user.getName()).isEqualTo("Old");
        assertThat(user.getTimeZone()).isEqualTo("UTC");
    }

    @Test
    void completingOnboardingAgainIsRefusedAndLeavesTheProfileUntouched() {
        User user = persistedUser("user-6", "discord-6", "X");
        user.setName("Kept");
        user.setCountry("AR");
        when(userRepository.findById("user-6")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.completeOnboarding("user-6", new CompleteOnboardingRequest("Other", "CL", "UTC")))
                .isInstanceOfSatisfying(ConflictException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(ConflictException.ONBOARDING_ALREADY_COMPLETED));
        assertThat(user.getName()).isEqualTo("Kept");
        assertThat(user.getCountry()).isEqualTo("AR");
    }

    @Test
    void updatesTheProfileOfSomebodyPastOnboarding() {
        User user = persistedUser("user-7", "discord-7", "X");
        user.setName("Old");
        user.setCountry("AR");
        when(userRepository.findById("user-7")).thenReturn(Optional.of(user));
        when(userRoleRepository.findActiveRoleNames("user-7")).thenReturn(Set.of("Player"));
        when(masterRepository.existsByUser_IdAndStatus("user-7", MasterRowStatus.Created)).thenReturn(false);
        when(userMapper.toDetailResponse(user, Set.of("Player"), false))
                .thenReturn(new UserDetailResponse("user-7", "New", "CL", null, false, Set.of("Player"), false));

        userService.updateProfile("user-7", new UpdateUserRequest("New", "CL", null));

        assertThat(user.getName()).isEqualTo("New");
        assertThat(user.getCountry()).isEqualTo("CL");
    }

    @Test
    void editingTheProfileBeforeOnboardingIsRefused() {
        User user = persistedUser("user-8", "discord-8", "X");
        when(userRepository.findById("user-8")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateProfile("user-8", new UpdateUserRequest("New", "CL", null)))
                .isInstanceOfSatisfying(ConflictException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(ConflictException.ONBOARDING_PENDING));
        assertThat(user.getName()).isNull();
    }

    @Test
    void detailResponseFlagsAMasterOfAtLeastOneTableEvenWithoutThePlatformRole() {
        User user = persistedUser("user-5", "discord-5", "X");
        when(userRepository.findById("user-5")).thenReturn(Optional.of(user));
        when(userRoleRepository.findActiveRoleNames("user-5")).thenReturn(Set.of("Player"));
        when(masterRepository.existsByUser_IdAndStatus("user-5", MasterRowStatus.Created)).thenReturn(true);
        when(userMapper.toDetailResponse(user, Set.of("Player"), true))
                .thenReturn(new UserDetailResponse("user-5", "X", null, null, true, Set.of("Player"), true));

        UserDetailResponse response = userService.getDetailResponse("user-5");

        assertThat(response.hasManagedTables()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "a", " a ", "/discord_name a", "ab,c", "/discord_name"})
    void aSearchShorterThanTheMinimumFindsNobodyAndNeverReachesTheDatabase(String query) {
        PageResponse<UserSummaryResponse> page = userService.search(query, PageRequest.of(0, 10));

        assertThat(page.content()).isEmpty();
        verify(userRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void aNullSearchFindsNobody() {
        assertThat(userService.search(null, PageRequest.of(0, 10)).content()).isEmpty();
        verify(userRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void aSearchOfTheMinimumLengthIsServedAndCappedToTheFirstPageOfTwentyAtMost() {
        when(userRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<User>(List.of()));

        userService.search(" ab ", PageRequest.of(7, 100, Sort.by(Sort.Direction.DESC, "discordUsername")));

        ArgumentCaptor<Pageable> served = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findAll(any(Specification.class), served.capture());
        assertThat(served.getValue().getPageNumber()).isZero();
        assertThat(served.getValue().getPageSize()).isEqualTo(UserService.MAX_SEARCH_RESULTS).isEqualTo(20);
    }

    @Test
    void theOrderOfASearchIsTheServersAndNeverTheClients() {
        when(userRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        userService.search("ab", PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")));

        ArgumentCaptor<Pageable> served = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findAll(any(Specification.class), served.capture());
        assertThat(served.getValue().getSort()).isEqualTo(Sort.by("discordUsername", "id"));
    }

    @Test
    void aSmallerPageThanTheCapIsKept() {
        when(userRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        userService.search("ab", PageRequest.of(0, 10));

        ArgumentCaptor<Pageable> served = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findAll(any(Specification.class), served.capture());
        assertThat(served.getValue().getPageSize()).isEqualTo(10);
    }

    private User persistedUser(String id, String discordId, String discordUsername) {
        User user = new User(discordId, discordUsername);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
