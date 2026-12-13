package com.centraldungeon.features.tables;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.centraldungeon.features.catalogs.CatalogType;
import com.centraldungeon.features.catalogs.TableCatalogService;
import com.centraldungeon.features.catalogs.dto.CatalogValueResponse;
import com.centraldungeon.features.notifications.NotificationService;
import com.centraldungeon.features.notifications.NotificationType;
import com.centraldungeon.features.tables.dto.AddMasterRequest;
import com.centraldungeon.common.exception.ConflictException;
import com.centraldungeon.common.exception.ForbiddenActionException;
import com.centraldungeon.common.exception.NotFoundException;
import com.centraldungeon.common.search.SearchQuery;
import com.centraldungeon.common.text.RichTextSanitizer;
import com.centraldungeon.features.files.TableFileService;
import com.centraldungeon.features.registrations.RegistrationService;
import com.centraldungeon.features.registrations.dto.MyRejectionResponse;
import com.centraldungeon.features.registrations.TableRegistration;
import com.centraldungeon.features.registrations.TableRegistrationRepository;
import com.centraldungeon.features.registrations.TableRegistrationStatus;
import com.centraldungeon.features.settings.SettingKey;
import com.centraldungeon.features.settings.SettingsService;
import com.centraldungeon.features.tables.dto.AssignMastersRequest;
import com.centraldungeon.features.tables.dto.AttendanceSummaryResponse;
import com.centraldungeon.features.tables.dto.ChangeTableStatusRequest;
import com.centraldungeon.features.tables.dto.CreateGameTableRequest;
import com.centraldungeon.features.tables.dto.GameTableDetailResponse;
import com.centraldungeon.features.tables.dto.GameTableHistoryResponse;
import com.centraldungeon.features.tables.dto.GameTableSummaryResponse;
import com.centraldungeon.features.tables.dto.MasterSummaryResponse;
import com.centraldungeon.features.tables.dto.SetSeekingPlayersRequest;
import com.centraldungeon.common.exception.InvalidRequestException;
import com.centraldungeon.features.tables.dto.TableScheduleEntry;
import com.centraldungeon.features.tables.dto.TableSections;
import com.centraldungeon.features.tables.dto.UpdateGameTableRequest;
import com.centraldungeon.features.users.User;
import com.centraldungeon.features.users.UserAuthSnapshot;
import com.centraldungeon.features.users.UserService;
import com.centraldungeon.features.users.UserStatus;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GameTableServiceTest {

    @Mock
    private GameTableRepository gameTableRepository;

    @Mock
    private TableTypeRepository tableTypeRepository;

    @Mock
    private TableRegistrationRepository tableRegistrationRepository;

    @Mock
    private TableStatusChangeRepository tableStatusChangeRepository;

    @Mock
    private MasterService masterService;

    @Mock
    private GameTableMapper gameTableMapper;

    @Mock
    private UserService userService;

    @Mock
    private TableScheduleService tableScheduleService;

    @Mock
    private ScheduleConflictService scheduleConflictService;

    @Mock
    private TableCatalogService tableCatalogService;

    @Mock
    private TableSessionService tableSessionService;

    @Mock
    private TableFileService tableFileService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private TableChangeNotifier tableChangeNotifier;

    @Mock
    private GameTableSearchResolver gameTableSearchResolver;

    @Mock
    private RegistrationService registrationService;

    /**
     * The platform-wide player cap. Stubbed generously on purpose: these
     * tests are about creating and editing tables, not about the cap, and its own cases live in
     * {@code SettingsServiceTest} and in the two written below.
     */
    @Mock
    private SettingsService settingsService;

    private GameTableService gameTableService;

    @BeforeEach
    void setUp() {
        lenient().when(settingsService.maxPlayersCap()).thenReturn(SettingKey.TABLES_MAX_PLAYERS_CAP.defaultValue());
        gameTableService = new GameTableService(
                gameTableRepository, tableTypeRepository, tableRegistrationRepository, tableStatusChangeRepository, masterService,
                gameTableMapper, userService, tableScheduleService, scheduleConflictService, tableCatalogService,
                tableSessionService, tableFileService, new RichTextSanitizer(), settingsService, notificationService,
                tableChangeNotifier, gameTableSearchResolver,
                // The real one over the same mocked repositories: every read of a concrete table in
                // these tests goes through it, and a mock would hide whether it does.
                new TableVisibilityService(gameTableRepository, tableRegistrationRepository, masterService),
                registrationService);
    }

    @Test
    void createsATableAndItsPrimaryMaster() {
        User creator = persistedUser("creator-1");
        when(userService.getById("creator-1")).thenReturn(creator);
        when(gameTableRepository.save(any(GameTable.class))).thenAnswer(invocation -> {
            GameTable table = invocation.getArgument(0);
            ReflectionTestUtils.setField(table, "id", "table-1");
            return table;
        });
        when(masterService.findByGameTable("table-1")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-1", "Test", null, null, null, TableSections.EMPTY, null, null, "Preparation", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        CreateGameTableRequest request = runnableRequest(null);
        GameTableDetailResponse response = gameTableService.create(request, "creator-1");

        assertThat(response.id()).isEqualTo("table-1");
        org.mockito.Mockito.verify(masterService).createPrimary(any(GameTable.class), org.mockito.ArgumentMatchers.eq(creator));
    }

    /** The optional sections are rich text like the description, so they are stored sanitized. */
    @Test
    void createStoresTheSectionsSanitized() {
        User creator = persistedUser("creator-1");
        when(userService.getById("creator-1")).thenReturn(creator);
        when(gameTableRepository.save(any(GameTable.class))).thenAnswer(invocation -> {
            GameTable table = invocation.getArgument(0);
            ReflectionTestUtils.setField(table, "id", "table-1");
            return table;
        });
        when(masterService.findByGameTable("table-1")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-1", "Draft"));
        CreateGameTableRequest request = new CreateGameTableRequest(
                "Test", null, null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null, null,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))),
                new TableSections("<p>Point buy</p><script>alert(1)</script>", null, "<p>Dice</p>", "<p>X card</p>"));

        gameTableService.create(request, "creator-1");

        ArgumentCaptor<GameTable> saved = ArgumentCaptor.forClass(GameTable.class);
        verify(gameTableRepository).save(saved.capture());
        assertThat(saved.getValue().getCharacterCreation()).isEqualTo("<p>Point buy</p>");
        assertThat(saved.getValue().getWhatToExpect()).isNull();
        assertThat(saved.getValue().getEquipment()).isEqualTo("<p>Dice</p>");
        assertThat(saved.getValue().getSafety()).isEqualTo("<p>X card</p>");
    }

    /** Editing replaces the sections whole: what is sent is stored sanitized, and what is left out is cleared. */
    @Test
    void updateReplacesTheSectionsSanitized() {
        GameTable table = persistedTable("table-sections", GameTableStatus.Draft);
        table.setEquipment("<p>Old dice</p>");
        when(gameTableRepository.findByIdForUpdate("table-sections")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-sections", "master-1")).thenReturn(true);
        when(masterService.findByGameTable("table-sections")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-sections", "Draft"));

        gameTableService.update(
                "table-sections",
                new UpdateGameTableRequest(
                        "Test", null, null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null, null,
                        List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))),
                        new TableSections(null, "<p>Horror</p><script>alert(1)</script>", null, null)),
                "master-1");

        assertThat(table.getWhatToExpect()).isEqualTo("<p>Horror</p>");
        assertThat(table.getEquipment()).isNull();
    }

    @Test
    void rejectsCreationWithAnUnknownTableType() {
        when(userService.getById("creator-1")).thenReturn(persistedUser("creator-1"));
        when(tableTypeRepository.findById("missing-type")).thenReturn(Optional.empty());

        CreateGameTableRequest request = runnableRequest("missing-type");

        assertThatThrownBy(() -> gameTableService.create(request, "creator-1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("a table with no system is not created: it has to say what is played")
    void rejectsCreationWithoutASystem() {
        CreateGameTableRequest request = new CreateGameTableRequest(
                "Test", null, null, null, null, List.of(), List.of("tag-1"), List.of("platform-1"), null, null, null,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);

        assertThatThrownBy(() -> gameTableService.create(request, "creator-1"))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(exception -> ((InvalidRequestException) exception).getErrorCode())
                .isEqualTo("TABLE_NEEDS_SYSTEM");
        // Nothing is written when the draft does not hold together: the check runs before the save.
        verify(gameTableRepository, never()).save(any(GameTable.class));
    }

    @Test
    @DisplayName("a table with no platform is not created: it has to say where it is played")
    void rejectsCreationWithoutAPlatform() {
        CreateGameTableRequest request = new CreateGameTableRequest(
                "Test", null, null, null, null, List.of("system-1"), List.of("tag-1"), null, null, null, null,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);

        assertThatThrownBy(() -> gameTableService.create(request, "creator-1"))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(exception -> ((InvalidRequestException) exception).getErrorCode())
                .isEqualTo("TABLE_NEEDS_PLATFORM");
        verify(gameTableRepository, never()).save(any(GameTable.class));
    }

    @Test
    @DisplayName("a table with no schedule is not created: it has to say when it is played")
    void rejectsCreationWithoutASchedule() {
        CreateGameTableRequest request = new CreateGameTableRequest(
                "Test", null, null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null, null, List.of(), null);

        assertThatThrownBy(() -> gameTableService.create(request, "creator-1"))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(exception -> ((InvalidRequestException) exception).getErrorCode())
                .isEqualTo("TABLE_NEEDS_SCHEDULE");
        verify(gameTableRepository, never()).save(any(GameTable.class));
    }

    @Test
    @DisplayName("a table with no tags is not created: it has to be findable by subject")
    void rejectsCreationWithoutATag() {
        CreateGameTableRequest request = new CreateGameTableRequest(
                "Test", null, null, null, null, List.of("system-1"), List.of(), List.of("platform-1"), null, null, null,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);

        assertThatThrownBy(() -> gameTableService.create(request, "creator-1"))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(exception -> ((InvalidRequestException) exception).getErrorCode())
                .isEqualTo("TABLE_NEEDS_TAG");
        verify(gameTableRepository, never()).save(any(GameTable.class));
    }

    /** A draft that carries the three things a table requires (schedule, tags, platform), so a test about something else gets past them. */
    private static CreateGameTableRequest runnableRequest(@Nullable String tableTypeId) {
        return new CreateGameTableRequest(
                "Test", null, null, null, tableTypeId, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null, null,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);
    }

    private static CreateGameTableRequest requestAskingFor(@Nullable Integer maxPlayers) {
        return new CreateGameTableRequest(
                "Test", null, null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null,
                maxPlayers, List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);
    }

    /**
     * <b>The platform-wide player cap</b>: {@code
     * maxPlayers} was only {@code @Positive}, so a table could be created for two billion people. The
     * error carries the cap because "too many" without the number tells nobody what to type.
     */
    @Test
    @DisplayName("a table above the platform player cap is not created")
    void rejectsCreationAboveThePlayerCap() {
        CreateGameTableRequest request = requestAskingFor(500);

        assertThatThrownBy(() -> gameTableService.create(request, "creator-1"))
                .isInstanceOfSatisfying(InvalidRequestException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo("MAX_PLAYERS_ABOVE_CAP");
                    assertThat(error.getErrorParams()).containsEntry("maxPlayersCap", "12");
                });
        // The check runs before the save, like every other draft rule here.
        verify(gameTableRepository, never()).save(any(GameTable.class));
    }

    /**
     * And a table with no cap at all stays legal: {@code null} means "no cap", which is the
     * absence of a number rather than a number above the ceiling.
     */
    @Test
    @DisplayName("a table with no player cap is unaffected by the platform cap")
    void acceptsCreationWithoutAPlayerCap() {
        User creator = persistedUser("creator-1");
        when(userService.getById("creator-1")).thenReturn(creator);
        when(gameTableRepository.save(any(GameTable.class))).thenAnswer(invocation -> {
            GameTable table = invocation.getArgument(0);
            ReflectionTestUtils.setField(table, "id", "table-uncapped");
            return table;
        });
        when(masterService.findByGameTable("table-uncapped")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-uncapped", "Test", null, null, null, TableSections.EMPTY, null, null, "Preparation", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        assertThat(gameTableService.create(requestAskingFor(null), "creator-1").id()).isEqualTo("table-uncapped");
    }

    @Test
    void cannotApproveATableThatIsNotInPreparation() {
        GameTable table = persistedTable("table-3", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-3")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.approve("table-3", "admin-1")).isInstanceOf(ConflictException.class);
    }

    @Test
    void approveTransitionsPreparationToOpenedAndRecordsHistory() {
        GameTable table = persistedTable("table-4", GameTableStatus.Preparation);
        User admin = persistedUser("admin-1");
        when(gameTableRepository.findByIdForUpdate("table-4")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(admin);
        when(masterService.findByGameTable("table-4")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-4", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.approve("table-4", "admin-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Opened);
        org.mockito.Mockito.verify(tableStatusChangeRepository).save(any(TableStatusChange.class));
    }

    /**
     * The tray's rule, case 1 of 3: <b>a table nobody claimed is approved</b>.
     *
     * <p>It was the other way round for a while and it broke the real application: with "resolving requires it to be
     * claimed", every resolution from a screen with no claim button answered 409 over a
     * reservation the screen could not offer. What the tray buys is "if one admin takes it, it goes down for everybody", so an
     * item nobody owns is not the situation to prevent: resolving it is an implicit claim. This test is
     * the one that fails if somebody tightens the rule again.
     */
    @Test
    void approvesATableNobodyClaimed() {
        GameTable table = persistedTable("table-free", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-free")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(masterService.findByGameTable("table-free")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-free", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.approve("table-free", "admin-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Opened);
    }

    /** Case 2 of 3: the table the actor already holds, which is the path down from the tray. */
    @Test
    void approvesATableTheActorAlreadyClaimed() {
        GameTable table = persistedTable("table-mine", GameTableStatus.Preparation);
        User admin = persistedUser("admin-1");
        claimedBy(table, admin);
        when(gameTableRepository.findByIdForUpdate("table-mine")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(admin);
        when(masterService.findByGameTable("table-mine")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-mine", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.approve("table-mine", "admin-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Opened);
    }

    /**
     * Case 3 of 3, and the only one refused: the table <b>another</b> admin holds. A stale link, a second
     * tab, a tray that has not refreshed - the three ways of taking work off a colleague's desk.
     */
    @Test
    void cannotApproveATableAnotherAdminClaimed() {
        GameTable table = persistedTable("table-taken", GameTableStatus.Preparation);
        claimedBy(table, persistedUser("admin-2"));
        when(gameTableRepository.findByIdForUpdate("table-taken")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.approve("table-taken", "admin-1"))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.ITEM_ALREADY_CLAIMED);

        // And it left nothing half done: not the transition, not the history row, not the bell.
        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Preparation);
        verify(tableStatusChangeRepository, never()).save(any(TableStatusChange.class));
        verify(notificationService, never()).notifyReviewOutcome(any(), any(), any());
    }

    /** Requesting changes is the other half of the same act, and the rule holds for both alike. */
    @Test
    void cannotRequestChangesOnATableAnotherAdminClaimed() {
        GameTable table = persistedTable("table-taken-2", GameTableStatus.Preparation);
        claimedBy(table, persistedUser("admin-2"));
        when(gameTableRepository.findByIdForUpdate("table-taken-2")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.requestChanges(
                        "table-taken-2", "admin-1", new ChangeTableStatusRequest("Falta la agenda")))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.ITEM_ALREADY_CLAIMED);

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Preparation);
    }

    /**
     * The order of the two 409s: if the table is not even under review, that is what has to be said.
     * Naming the colleague who claimed a table that no longer needs reviewing would send the reader to
     * ask them about nothing.
     */
    @Test
    void aTableOutOfReviewSaysSoBeforeNamingWhoeverHoldsIt() {
        GameTable table = persistedTable("table-opened", GameTableStatus.Opened);
        claimedBy(table, persistedUser("admin-2"));
        when(gameTableRepository.findByIdForUpdate("table-opened")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.approve("table-opened", "admin-1"))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isNotEqualTo(ConflictException.ITEM_ALREADY_CLAIMED);
    }

    @Test
    void onlyThePrimaryMasterCanStartATable() {
        GameTable table = persistedTable("table-2", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-2")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-2")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-2", "secondary-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.start("table-2", "secondary-1")).isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void onlyThePrimaryMasterCanAskToFinishATable() {
        GameTable table = persistedTable("table-2b", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-2b")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-2b")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-2b", "secondary-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.markFinishRequested("table-2b", "secondary-1"))
                .isInstanceOf(ForbiddenActionException.class);
        assertThat(table.getStatus()).isEqualTo(GameTableStatus.InProgress);
    }

    @Test
    void assignInitialMastersOpensAnUnassignedTable() {
        GameTable table = persistedTable("table-unassigned", GameTableStatus.Unassigned);
        User admin = persistedUser("admin-1");
        when(gameTableRepository.findByIdForUpdate("table-unassigned")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(admin);
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-unassigned")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-unassigned", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.assignInitialMasters(
                "table-unassigned", new AssignMastersRequest("primary-1", List.of()), "admin-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Opened);
        org.mockito.Mockito.verify(masterService).assignInitialMasters(table, "primary-1", List.of());
    }

    /**
     * The one assignment nobody asked for. An admin creates the table and hands it over, so
     * without the bell the new master finds out by stumbling on a table they had never seen.
     */
    @Test
    void tellsEveryMasterItJustAssignedThatTheyNowRunTheTable() {
        GameTable table = persistedTable("table-handed-over", GameTableStatus.Unassigned);
        when(gameTableRepository.findByIdForUpdate("table-handed-over")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        User primary = persistedUser("primary-1");
        User second = persistedUser("second-1");
        when(userService.getById("primary-1")).thenReturn(primary);
        when(userService.getById("second-1")).thenReturn(second);
        when(masterService.findByGameTable("table-handed-over")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-handed-over", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.assignInitialMasters(
                "table-handed-over", new AssignMastersRequest("primary-1", List.of("second-1")), "admin-1");

        // The co-master too: being added to somebody else's table is news for whoever is added.
        org.mockito.Mockito.verify(notificationService).notifyMasterAssigned("primary-1", table);
        org.mockito.Mockito.verify(notificationService).notifyMasterAssigned("second-1", table);
        // R1 measures every master being assigned, the co-master included, before the table opens.
        verify(tableScheduleService).requireNoClash(eq(List.of(primary, second)), eq("table-handed-over"), any(), eq("admin-1"));
    }

    /**
     * Review is a wait whose other side the master cannot see. The table sits there and nothing
     * on their screen changes until an admin acts, so the bell is the only thing that says it came out.
     */
    @Test
    void tellsTheMastersWhenTheirTableComesOutOfReviewApproved() {
        GameTable table = persistedTable("table-approved", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-approved")).thenReturn(Optional.of(table));
        when(masterService.findByGameTable("table-approved"))
                .thenReturn(List.of(new Master(table, persistedUser("master-1"), MasterType.Primary)));
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-approved", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.approve("table-approved", "admin-1");

        org.mockito.Mockito.verify(notificationService)
                .notifyReviewOutcome("master-1", table, NotificationType.TableApproved);
    }

    @Test
    void tellsTheMastersWhenTheirTableIsSentBackForChanges() {
        GameTable table = persistedTable("table-bounced", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-bounced")).thenReturn(Optional.of(table));
        when(masterService.findByGameTable("table-bounced"))
                .thenReturn(List.of(new Master(table, persistedUser("master-1"), MasterType.Primary)));
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-bounced", "Test", null, null, null, TableSections.EMPTY, null, null, "ChangesRequested", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.requestChanges("table-bounced", "admin-1", new ChangeTableStatusRequest("Falta la agenda"));

        // The reason is not in the notification: it is mandatory on the transition and kept in the
        // status history, which is where the master reads it whole.
        org.mockito.Mockito.verify(notificationService)
                .notifyReviewOutcome("master-1", table, NotificationType.TableChangesRequested);
    }

    /** A new co-master's week is measured too: a clash refuses them and nobody is told they joined. */
    @Test
    void refusesACoMasterWhoseOtherTablesClashWithThisOne() {
        GameTable table = persistedTable("table-co-clash", GameTableStatus.Opened);
        User joining = persistedUser("second-1");
        when(gameTableRepository.findById("table-co-clash")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-co-clash", "second-1")).thenReturn(false);
        when(userService.getById("second-1")).thenReturn(joining);
        org.mockito.Mockito.doThrow(new ConflictException("clash", ConflictException.MASTER_SCHEDULE_CONFLICT))
                .when(tableScheduleService).requireNoClash(eq(List.of(joining)), eq("table-co-clash"), any(), eq("primary-1"));

        assertThatThrownBy(() -> gameTableService.addOrPromoteMaster(
                        "table-co-clash", "primary-1", new AddMasterRequest("second-1", MasterType.Secondary)))
                .isInstanceOf(ConflictException.class);

        verify(notificationService, never()).notifyMasterAssigned(any(), any());
    }

    /** Being promoted is not news: they already ran the table and are watching the screen that did it. */
    @Test
    void doesNotAnnounceAPromotionOfSomebodyWhoAlreadyRanTheTable() {
        GameTable table = persistedTable("table-promote", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-promote")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-promote", "second-1")).thenReturn(true);
        when(masterService.findByGameTable("table-promote")).thenReturn(List.of());

        gameTableService.addOrPromoteMaster("table-promote", "primary-1", new AddMasterRequest("second-1", MasterType.Primary));

        org.mockito.Mockito.verify(notificationService, org.mockito.Mockito.never())
                .notifyMasterAssigned(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void cannotAssignMastersToATableThatIsNotUnassigned() {
        GameTable table = persistedTable("table-5b", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-5b")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.assignInitialMasters(
                        "table-5b", new AssignMastersRequest("primary-1", List.of()), "admin-1"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void adminCanCancelATableEvenWithoutBeingItsMaster() {
        GameTable table = persistedTable("table-6b", GameTableStatus.Opened);
        User admin = persistedUser("admin-1");
        when(gameTableRepository.findByIdForUpdate("table-6b")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-6b", "admin-1")).thenReturn(false);
        when(userService.loadAuthSnapshot("admin-1")).thenReturn(new UserAuthSnapshot("admin-1", UserStatus.Allowed, Set.of("Admin")));
        when(userService.getById("admin-1")).thenReturn(admin);
        when(masterService.findByGameTable("table-6b")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-6b", "Test", null, null, null, TableSections.EMPTY, null, null, "Canceled", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.cancel("table-6b", "admin-1", new ChangeTableStatusRequest("No hay suficientes jugadores"));

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Canceled);
    }

    @Test
    void someoneWhoIsNeitherPrimaryNorAdminCannotCancel() {
        GameTable table = persistedTable("table-6c", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-6c")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-6c")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-6c", "secondary-1")).thenReturn(false);
        when(userService.loadAuthSnapshot("secondary-1")).thenReturn(new UserAuthSnapshot("secondary-1", UserStatus.Allowed, Set.of("Master")));

        assertThatThrownBy(() -> gameTableService.cancel("table-6c", "secondary-1", new ChangeTableStatusRequest("motivo")))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void cannotCancelATableThatIsAlreadyFinished() {
        GameTable table = persistedTable("table-6d", GameTableStatus.Finished);
        when(gameTableRepository.findByIdForUpdate("table-6d")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-6d", "primary-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.cancel("table-6d", "primary-1", new ChangeTableStatusRequest("motivo")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deletesADraftNobodyEverSaw() {
        GameTable table = persistedTable("table-7a", GameTableStatus.Preparation);
        User primary = persistedUser("primary-1");
        when(gameTableRepository.findByIdForUpdate("table-7a")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-7a", "primary-1")).thenReturn(true);
        when(tableRegistrationRepository.existsByGameTable_IdAndStatusIn(eq("table-7a"), any())).thenReturn(false);
        when(tableRegistrationRepository.findByGameTable_Id("table-7a")).thenReturn(List.of());
        when(userService.getById("primary-1")).thenReturn(primary);

        gameTableService.delete("table-7a", "primary-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Deleted);
        assertThat(table.getDeletedAt()).isNotNull();
        verify(masterService).softDeleteAllOfTable(eq("table-7a"), any());
    }

    /** A soft delete is the status and the date together, and the cascade shares the table's date. */
    @Test
    void deletingATableStampsItsApplicationsWithTheSameDate() {
        GameTable table = persistedTable("table-7d", GameTableStatus.Preparation);
        TableRegistration rejected = new TableRegistration(table, persistedUser("player-1"), null);
        rejected.setStatus(TableRegistrationStatus.Rejected);
        when(gameTableRepository.findByIdForUpdate("table-7d")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-7d", "primary-1")).thenReturn(true);
        when(tableRegistrationRepository.existsByGameTable_IdAndStatusIn(eq("table-7d"), any())).thenReturn(false);
        when(tableRegistrationRepository.findByGameTable_Id("table-7d")).thenReturn(List.of(rejected));
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));

        gameTableService.delete("table-7d", "primary-1");

        assertThat(rejected.getStatus()).isEqualTo(TableRegistrationStatus.Deleted);
        assertThat(rejected.getDeletedAt()).isNotNull().isEqualTo(table.getDeletedAt());
    }

    /** The line the lifecycle draws: what was once public is cancelled, never deleted. */
    @Test
    void cannotDeleteATableThatWasAlreadyPublic() {
        GameTable table = persistedTable("table-7b", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-7b")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-7b", "primary-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.delete("table-7b", "primary-1")).isInstanceOf(ConflictException.class);
    }

    @Test
    void cannotDeleteATableThatSomeoneAlreadyAppliedTo() {
        GameTable table = persistedTable("table-7c", GameTableStatus.ChangesRequested);
        when(gameTableRepository.findByIdForUpdate("table-7c")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-7c", "primary-1")).thenReturn(true);
        when(tableRegistrationRepository.existsByGameTable_IdAndStatusIn(eq("table-7c"), any())).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.delete("table-7c", "primary-1")).isInstanceOf(ConflictException.class);
    }

    @Test
    void someoneWhoIsNeitherPrimaryNorAdminCannotDelete() {
        GameTable table = persistedTable("table-7d", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-7d")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-7d")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-7d", "secondary-1")).thenReturn(false);
        when(masterService.canOversee("table-7d", "secondary-1")).thenReturn(true);
        when(userService.loadAuthSnapshot("secondary-1")).thenReturn(new UserAuthSnapshot("secondary-1", UserStatus.Allowed, Set.of("Master")));

        assertThatThrownBy(() -> gameTableService.delete("table-7d", "secondary-1")).isInstanceOf(ForbiddenActionException.class);
    }

    /** A deleted table exists for nobody: 404 and not 403. */
    @Test
    void aDeletedTableIsNotFound() {
        GameTable table = persistedTable("table-7e", GameTableStatus.Deleted);
        when(gameTableRepository.findById("table-7e")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.getDetail("table-7e", "player-1")).isInstanceOf(NotFoundException.class);
    }

    // ---------------------- the reads that close themselves when Player -> Blocked happens

    /**
     * <b>A regression test.</b> {@code /my/tables} was not touched by the veto work, and the
     * <b>only</b> thing protecting it is that it filters on {@code status = Player}: moving somebody to
     * {@code Blocked} takes them out of that filter and the table leaves their listing. This test is
     * what would speak up if that filter were ever loosened to "any live registration".
     *
     * <p>And {@code PauseRequested} does count as live: it is part of {@link
     * GameTableService#LIVE_MINE_STATUSES} since the state got a producer - a table whose master has
     * asked for a pause is still being played, and making it vanish while an admin thinks it over would
     * be worse than the orphaned state it replaced.
     */
    @Test
    void myTablesFilterByPlayerAndByLiveStatusIncludingPauseRequested() {
        ArgumentCaptor<List<GameTableStatus>> statuses = ArgumentCaptor.captor();
        when(tableRegistrationRepository.findByUser_IdAndStatusAndGameTable_StatusIn(
                        eq("player-1"), eq(TableRegistrationStatus.Player), statuses.capture(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        gameTableService.listMine("player-1", PageRequest.of(0, 20));

        assertThat(statuses.getValue())
                .containsExactlyInAnyOrder(
                        GameTableStatus.Opened, GameTableStatus.InProgress,
                        GameTableStatus.PauseRequested, GameTableStatus.FinishRequested,
                        GameTableStatus.CancelRequested, GameTableStatus.Pause);
    }

    /** The same for the history: {@code Player} and nothing else is what closes it. */
    @Test
    void myHistoryAlsoFiltersByPlayer() {
        when(tableRegistrationRepository.findByUser_IdAndStatusAndGameTable_StatusIn(
                        eq("player-1"), eq(TableRegistrationStatus.Player), any(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        when(tableSessionService.summarizeByTables(any(), eq("player-1"))).thenReturn(java.util.Map.of());

        assertThat(gameTableService.listMineHistory("player-1", PageRequest.of(0, 20)).content()).isEmpty();

        verify(tableRegistrationRepository)
                .findByUser_IdAndStatusAndGameTable_StatusIn(
                        eq("player-1"), eq(TableRegistrationStatus.Player), any(), any());
    }

    // ------------------------------------- the veto in the detail

    /**
     * The detail of a table the actor is vetoed on answers {@code 404},
     * <b>never</b> {@code 403}. A 403 confirms what the 404 denies.
     */
    @Test
    void theDetailOfAVetoedTableIs404AndNeverA403() {
        GameTable table = persistedTable("table-veto-1", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-veto-1")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.existsByGameTable_IdAndUser_IdAndStatusIn(
                        "table-veto-1", "vetado", List.of(TableRegistrationStatus.Blocked)))
                .thenReturn(true);

        assertThatThrownBy(() -> gameTableService.getDetail("table-veto-1", "vetado"))
                .isInstanceOf(NotFoundException.class)
                .isNotInstanceOf(ForbiddenActionException.class);
    }

    /**
     * The public sessions and the shared files travel <em>inside</em> the
     * detail, so they inherit its answer - and what is pinned here is that the inheritance is real:
     * with the reader vetoed, those two reads <b>do not happen</b>. If they ever stopped travelling
     * inside the detail, two more checks would be needed, and this test is what would say so.
     */
    @Test
    void theSessionsAndFilesAreNotEvenReadWhenTheReaderIsVetoed() {
        GameTable table = persistedTable("table-veto-2", GameTableStatus.InProgress);
        when(gameTableRepository.findById("table-veto-2")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.existsByGameTable_IdAndUser_IdAndStatusIn(
                        "table-veto-2", "vetado", List.of(TableRegistrationStatus.Blocked)))
                .thenReturn(true);

        assertThatThrownBy(() -> gameTableService.getDetail("table-veto-2", "vetado"))
                .isInstanceOf(NotFoundException.class);

        verify(tableSessionService, never()).findPublicSessions(any());
        verify(tableFileService, never()).sharedFilesOf(anyString());
    }

    /** And somebody who is not vetoed still sees the whole table, sessions and files included. */
    @Test
    void somebodyNotVetoedStillSeesTheWholeDetail() {
        GameTable table = persistedTable("table-veto-3", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-veto-3")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.existsByGameTable_IdAndUser_IdAndStatusIn(
                        "table-veto-3", "player-1", List.of(TableRegistrationStatus.Blocked)))
                .thenReturn(false);
        when(masterService.findByGameTable("table-veto-3")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-veto-3", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        assertThat(gameTableService.getDetail("table-veto-3", "player-1")).isNotNull();

        verify(tableSessionService).findPublicSessions(table);
        verify(tableFileService).sharedFilesOf("table-veto-3");
    }

    /**
     * The rejection notice is the reader's own: the detail asks for it with the id from the token, and
     * a read with no actor - a transition answering the master - never asks at all.
     */
    @Test
    void theDetailCarriesTheRejectionOfTheActorOfTheTokenOnly() {
        GameTable table = persistedTable("table-rej-1", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-rej-1")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.existsByGameTable_IdAndUser_IdAndStatusIn(
                        "table-rej-1", "player-1", List.of(TableRegistrationStatus.Blocked)))
                .thenReturn(false);
        when(masterService.findByGameTable("table-rej-1")).thenReturn(List.of());
        MyRejectionResponse rejection = new MyRejectionResponse("No encaja", null, LocalDateTime.of(2026, 10, 1, 12, 0));
        when(registrationService.findMyRejection("table-rej-1", "player-1")).thenReturn(rejection);
        when(anyDetailMapping()).thenReturn(detailOf("table-rej-1", "Opened"));

        gameTableService.getDetail("table-rej-1", "player-1");

        ArgumentCaptor<MyRejectionResponse> passed = ArgumentCaptor.forClass(MyRejectionResponse.class);
        verify(gameTableMapper).toDetail(
                any(GameTable.class), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean(), passed.capture());
        assertThat(passed.getValue()).isSameAs(rejection);
        verify(registrationService, never()).findMyRejection(eq("table-rej-1"), ArgumentMatchers.argThat(id -> !id.equals("player-1")));
    }

    // ------------------------------------------------------------- the requested pause

    /**
     * {@code PauseRequested} is an orphan no more: this is its producer. <b>Any
     * master</b> may ask and not only the {@code Primary} - asking is not deciding, and a co-master who
     * cannot run next week's session is exactly the person with a reason to ask.
     */
    @Test
    void aMasterAsksForThePauseAndTheTableLandsInPauseRequested() {
        GameTable table = persistedTable("table-pause-1", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-pause-1")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-pause-1", "secondary-1")).thenReturn(true);
        when(userService.getById("secondary-1")).thenReturn(persistedUser("secondary-1"));
        when(masterService.findByGameTable("table-pause-1")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-pause-1", "Test", null, null, null, TableSections.EMPTY, null, null, "PauseRequested", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.markPauseRequested("table-pause-1", "secondary-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.PauseRequested);
        verify(tableStatusChangeRepository).save(any(TableStatusChange.class));
    }

    /** Somebody who does not run the table cannot ask for anything about it. */
    @Test
    void anOutsiderCannotAskForThePause() {
        GameTable table = persistedTable("table-pause-2", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-pause-2")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-pause-2")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-pause-2", "stranger")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.markPauseRequested("table-pause-2", "stranger"))
                .isInstanceOf(ForbiddenActionException.class);
        assertThat(table.getStatus()).isEqualTo(GameTableStatus.InProgress);
    }

    /** Asking twice is a 409 with a code of its own: it is about the table, not about who asked. */
    @Test
    void askingToPauseATableAlreadyWaitingIs409WithItsOwnCode() {
        GameTable table = persistedTable("table-pause-3", GameTableStatus.PauseRequested);
        when(gameTableRepository.findByIdForUpdate("table-pause-3")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-pause-3", "master-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.markPauseRequested("table-pause-3", "master-1"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.PAUSE_ALREADY_REQUESTED);
    }

    /**
     * Approving it takes the table to {@code Pause} and <b>the resolution note is the
     * justification</b>: the admin already wrote why, and asking them for a
     * second reason would leave two answers to one question.
     */
    @Test
    void approvingThePauseAppliesItWithTheResolutionNoteAsTheJustification() {
        GameTable table = persistedTable("table-pause-4", GameTableStatus.PauseRequested);
        when(gameTableRepository.findByIdForUpdate("table-pause-4")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(masterService.findByGameTable("table-pause-4")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-pause-4", "Test", null, null, null, TableSections.EMPTY, null, null, "Pause", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.applyApprovedPause("table-pause-4", "admin-1", "master-1", "The master is moving house");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Pause);
        ArgumentCaptor<TableStatusChange> change = ArgumentCaptor.forClass(TableStatusChange.class);
        verify(tableStatusChangeRepository).save(change.capture());
        assertThat(change.getValue().getJustification()).isEqualTo("The master is moving house");
        assertThat(change.getValue().getFromStatus()).isEqualTo(GameTableStatus.PauseRequested);
        // The requester is passed on so they are not told twice: they already get the answer to their request.
        verify(tableChangeNotifier).announceTransition(table, NotificationType.TablePaused, "admin-1", "master-1");
    }

    /**
     * <b>And rejecting it has an effect</b>, which is what is new: a rejection used to do
     * nothing. Asking for the pause already moved the table, so saying no has to move it back -
     * otherwise it is stranded in {@code PauseRequested} with no door out.
     */
    @Test
    void rejectingThePausePutsTheTableBackInProgress() {
        GameTable table = persistedTable("table-pause-5", GameTableStatus.PauseRequested);
        when(gameTableRepository.findByIdForUpdate("table-pause-5")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(masterService.findByGameTable("table-pause-5")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-pause-5", "Test", null, null, null, TableSections.EMPTY, null, null, "InProgress", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.revertRequestedPause("table-pause-5", "admin-1", "The table has only just started");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.InProgress);
        ArgumentCaptor<TableStatusChange> change = ArgumentCaptor.forClass(TableStatusChange.class);
        verify(tableStatusChangeRepository).save(change.capture());
        assertThat(change.getValue().getToStatus()).isEqualTo(GameTableStatus.InProgress);
        assertThat(change.getValue().getJustification()).isEqualTo("The table has only just started");
    }

    // ------------------------------------------------- the requested finish and cancel

    /** Unlike the pause, only the Primary may ask to close the table. */
    @Test
    void thePrimaryAsksToFinishAndTheTableLandsInFinishRequested() {
        GameTable table = persistedTable("table-fin-1", GameTableStatus.InProgress);
        table.setSeekingPlayers(true);
        when(gameTableRepository.findByIdForUpdate("table-fin-1")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-fin-1", "primary-1")).thenReturn(true);
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-fin-1")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-fin-1", "FinishRequested"));

        gameTableService.markFinishRequested("table-fin-1", "primary-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.FinishRequested);
        assertThat(table.isSeekingPlayers()).isFalse();
        assertThat(table.getClosedAt()).isNull();
    }

    @Test
    void askingToFinishATableThatIsNotInProgressIs409() {
        GameTable table = persistedTable("table-fin-2", GameTableStatus.Pause);
        when(gameTableRepository.findByIdForUpdate("table-fin-2")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-fin-2", "primary-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.markFinishRequested("table-fin-2", "primary-1"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void aCoMasterCannotAskToCancelATable() {
        GameTable table = persistedTable("table-can-1", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-can-1")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-can-1")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-can-1", "secondary-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.markCancelRequested("table-can-1", "secondary-1"))
                .isInstanceOf(ForbiddenActionException.class);
        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Opened);
    }

    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Opened", "InProgress", "Pause"})
    void thePrimaryAsksToCancelFromEveryPublicLiveStatus(GameTableStatus from) {
        GameTable table = persistedTable("table-can-2", from);
        when(gameTableRepository.findByIdForUpdate("table-can-2")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-can-2", "primary-1")).thenReturn(true);
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-can-2")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-can-2", "CancelRequested"));

        gameTableService.markCancelRequested("table-can-2", "primary-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.CancelRequested);
        ArgumentCaptor<TableStatusChange> change = ArgumentCaptor.forClass(TableStatusChange.class);
        verify(tableStatusChangeRepository).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(from);
    }

    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Draft", "Preparation", "ChangesRequested", "PauseRequested", "CancelRequested", "Finished"})
    void askingToCancelFromAnyOtherStatusIs409(GameTableStatus from) {
        GameTable table = persistedTable("table-can-3", from);
        when(gameTableRepository.findByIdForUpdate("table-can-3")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-can-3", "primary-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.markCancelRequested("table-can-3", "primary-1"))
                .isInstanceOf(ConflictException.class);
        assertThat(table.getStatus()).isEqualTo(from);
    }

    @Test
    void approvingTheFinishClosesTheTableAndTellsEverybodyButTheAdminAndTheRequester() {
        GameTable table = persistedTable("table-fin-3", GameTableStatus.FinishRequested);
        when(gameTableRepository.findByIdForUpdate("table-fin-3")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(anyDetailMapping()).thenReturn(detailOf("table-fin-3", "Finished"));

        gameTableService.applyApprovedFinish("table-fin-3", "admin-1", "primary-1", "Well played");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Finished);
        assertThat(table.getClosedAt()).isNotNull();
        ArgumentCaptor<TableStatusChange> change = ArgumentCaptor.forClass(TableStatusChange.class);
        verify(tableStatusChangeRepository).save(change.capture());
        assertThat(change.getValue().getJustification()).isEqualTo("Well played");
        verify(tableChangeNotifier).announceTransition(table, NotificationType.TableFinished, "admin-1", "primary-1");
    }

    @Test
    void approvingTheCancellationCancelsTheTableAndSealsClosedAt() {
        GameTable table = persistedTable("table-can-4", GameTableStatus.CancelRequested);
        when(gameTableRepository.findByIdForUpdate("table-can-4")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(anyDetailMapping()).thenReturn(detailOf("table-can-4", "Canceled"));

        gameTableService.applyApprovedCancel("table-can-4", "admin-1", "primary-1", "Agreed");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Canceled);
        assertThat(table.getClosedAt()).isNotNull();
        verify(tableChangeNotifier).announceTransition(table, NotificationType.TableCanceled, "admin-1", "primary-1");
    }

    @Test
    void approvingARequestThatIsNoLongerWaitingIs409() {
        GameTable table = persistedTable("table-can-5", GameTableStatus.Canceled);
        when(gameTableRepository.findByIdForUpdate("table-can-5")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.applyApprovedCancel("table-can-5", "admin-1", "primary-1", "Agreed"))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> gameTableService.revertRequestedCancel("table-can-5", "admin-1", "No"))
                .isInstanceOf(ConflictException.class);
    }

    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Opened", "InProgress", "Pause"})
    void rejectingTheCancellationSendsTheTableBackWhereItCameFrom(GameTableStatus origin) {
        GameTable table = persistedTable("table-can-6", GameTableStatus.CancelRequested);
        TableStatusChange asked = new TableStatusChange(table, origin, GameTableStatus.CancelRequested, persistedUser("primary-1"), null);
        when(gameTableRepository.findByIdForUpdate("table-can-6")).thenReturn(Optional.of(table));
        when(tableStatusChangeRepository.findFirstByGameTable_IdAndToStatusOrderByCreatedAtDescIdDesc(
                        "table-can-6", GameTableStatus.CancelRequested))
                .thenReturn(Optional.of(asked));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(anyDetailMapping()).thenReturn(detailOf("table-can-6", origin.name()));

        gameTableService.revertRequestedCancel("table-can-6", "admin-1", "Keep playing");

        assertThat(table.getStatus()).isEqualTo(origin);
        assertThat(table.getClosedAt()).isNull();
        ArgumentCaptor<TableStatusChange> change = ArgumentCaptor.forClass(TableStatusChange.class);
        verify(tableStatusChangeRepository).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(GameTableStatus.CancelRequested);
        assertThat(change.getValue().getToStatus()).isEqualTo(origin);
        assertThat(change.getValue().getJustification()).isEqualTo("Keep playing");
    }

    @Test
    void rejectingTheFinishPutsTheTableBackInProgress() {
        GameTable table = persistedTable("table-fin-4", GameTableStatus.FinishRequested);
        TableStatusChange asked =
                new TableStatusChange(table, GameTableStatus.InProgress, GameTableStatus.FinishRequested, persistedUser("primary-1"), null);
        when(gameTableRepository.findByIdForUpdate("table-fin-4")).thenReturn(Optional.of(table));
        when(tableStatusChangeRepository.findFirstByGameTable_IdAndToStatusOrderByCreatedAtDescIdDesc(
                        "table-fin-4", GameTableStatus.FinishRequested))
                .thenReturn(Optional.of(asked));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(anyDetailMapping()).thenReturn(detailOf("table-fin-4", "InProgress"));

        gameTableService.revertRequestedFinish("table-fin-4", "admin-1", "One more session");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.InProgress);
    }

    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Opened", "InProgress", "PauseRequested", "FinishRequested", "CancelRequested", "Pause"})
    void thePrimaryCannotCancelAPublicTableDirectly(GameTableStatus from) {
        GameTable table = persistedTable("table-can-7", from);
        when(gameTableRepository.findByIdForUpdate("table-can-7")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-can-7", "primary-1")).thenReturn(true);
        when(userService.loadAuthSnapshot("primary-1"))
                .thenReturn(new UserAuthSnapshot("primary-1", UserStatus.Allowed, Set.of("Master")));

        assertThatThrownBy(() -> gameTableService.cancel("table-can-7", "primary-1", new ChangeTableStatusRequest("motivo")))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.CANCEL_NEEDS_REVIEW);
        assertThat(table.getStatus()).isEqualTo(from);
    }

    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Preparation", "ChangesRequested"})
    void thePrimaryStillCancelsDirectlyATableNobodySaw(GameTableStatus from) {
        GameTable table = persistedTable("table-can-8", from);
        when(gameTableRepository.findByIdForUpdate("table-can-8")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-can-8", "primary-1")).thenReturn(true);
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-can-8")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-can-8", "Canceled"));

        gameTableService.cancel("table-can-8", "primary-1", new ChangeTableStatusRequest("motivo"));

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Canceled);
    }

    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Opened", "InProgress", "Pause", "PauseRequested", "FinishRequested", "CancelRequested"})
    void anAdminCancelsDirectlyFromEveryLiveStatus(GameTableStatus from) {
        GameTable table = persistedTable("table-can-9", from);
        when(gameTableRepository.findByIdForUpdate("table-can-9")).thenReturn(Optional.of(table));
        when(userService.loadAuthSnapshot("admin-1")).thenReturn(adminSnapshot("admin-1"));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(masterService.findByGameTable("table-can-9")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-can-9", "Canceled"));

        gameTableService.cancel("table-can-9", "admin-1", new ChangeTableStatusRequest("motivo"));

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Canceled);
    }

    /**
     * The explorer's visibility rules - public statuses only, and never a table the actor runs
     * - moved into {@code GameTableSearchSpecification} when the search box arrived, so what a
     * unit test can still assert here is the mapping. The predicate itself is covered by
     * {@code GameTableSearchIT} against real MySQL, which is the only place a Criteria predicate can
     * be proven to mean what it says.
     */
    @Test
    void listMapsEveryTableTheExplorerQueryReturns() {
        GameTable table = persistedTable("table-4b", GameTableStatus.Opened);
        User primaryUser = persistedUser("someone-else");
        Master primary = new Master(table, primaryUser, MasterType.Primary);
        Pageable pageable = PageRequest.of(0, 20);
        when(gameTableSearchResolver.resolveCatalogTerms(any())).thenReturn(Map.of());
        when(gameTableRepository.findAll(ArgumentMatchers.<Specification<GameTable>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(table)));
        when(masterService.findByGameTable("table-4b")).thenReturn(List.of(primary));
        MasterSummaryResponse primarySummary = new MasterSummaryResponse("someone-else", "Someone Else", "Primary");
        when(gameTableMapper.toMasterSummary(primary)).thenReturn(primarySummary);
        GameTableSummaryResponse summary =
                new GameTableSummaryResponse("table-4b", "Test", "Opened", null, null, null, 0, List.of(), false, false, false, false, primarySummary);
        when(gameTableMapper.toSummary(table, 0, primarySummary, List.of(), false, false, false)).thenReturn(summary);

        var result = gameTableService.list(null, pageable, "player-1");

        assertThat(result.content()).containsExactly(summary);
    }

    /**
     * The "already applied" mark is the server's, computed for the reader of the token in one
     * query for the page - the client used to cross it against the first page of its own applications.
     */
    @Test
    void listMarksTheTablesTheReaderAlreadyAppliedTo() {
        GameTable table = persistedTable("table-applied", GameTableStatus.Opened);
        Master primary = new Master(table, persistedUser("someone-else"), MasterType.Primary);
        Pageable pageable = PageRequest.of(0, 20);
        when(gameTableSearchResolver.resolveCatalogTerms(any())).thenReturn(Map.of());
        when(gameTableRepository.findAll(ArgumentMatchers.<Specification<GameTable>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(table)));
        when(masterService.findByGameTable("table-applied")).thenReturn(List.of(primary));
        MasterSummaryResponse primarySummary = new MasterSummaryResponse("someone-else", "Someone Else", "Primary");
        when(gameTableMapper.toMasterSummary(primary)).thenReturn(primarySummary);
        when(tableRegistrationRepository.findTableIdsWithRegistration(
                        "player-1", List.of("table-applied"), List.of(TableRegistrationStatus.Candidate, TableRegistrationStatus.Player)))
                .thenReturn(List.of("table-applied"));

        gameTableService.list(null, pageable, "player-1");

        verify(gameTableMapper).toSummary(table, 0, primarySummary, List.of(), false, true, false);
    }

    /** A table the reader already plays at is marked as joined, on top of applied. */
    @Test
    void listMarksTheTablesTheReaderAlreadyPlaysAt() {
        GameTable table = persistedTable("table-joined", GameTableStatus.Opened);
        Master primary = new Master(table, persistedUser("someone-else"), MasterType.Primary);
        Pageable pageable = PageRequest.of(0, 20);
        when(gameTableSearchResolver.resolveCatalogTerms(any())).thenReturn(Map.of());
        when(gameTableRepository.findAll(ArgumentMatchers.<Specification<GameTable>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(table)));
        when(masterService.findByGameTable("table-joined")).thenReturn(List.of(primary));
        MasterSummaryResponse primarySummary = new MasterSummaryResponse("someone-else", "Someone Else", "Primary");
        when(gameTableMapper.toMasterSummary(primary)).thenReturn(primarySummary);
        when(tableRegistrationRepository.findTableIdsWithRegistration(
                        "player-1", List.of("table-joined"), List.of(TableRegistrationStatus.Candidate, TableRegistrationStatus.Player)))
                .thenReturn(List.of("table-joined"));
        when(tableRegistrationRepository.findTableIdsWithRegistration(
                        "player-1", List.of("table-joined"), List.of(TableRegistrationStatus.Player)))
                .thenReturn(List.of("table-joined"));

        gameTableService.list(null, pageable, "player-1");

        verify(gameTableMapper).toSummary(table, 0, primarySummary, List.of(), false, true, true);
    }

    /**
     * The resolution of catalog names happens before the query is built, and this is what says so: the service
     * hands the resolver a parsed query, not the raw string, and the criterion arrives as a term of
     * the field it was written with.
     */
    @Test
    void listResolvesCatalogCriteriaBeforeQueryingTheDatabase() {
        Pageable pageable = PageRequest.of(0, 20);
        when(gameTableSearchResolver.resolveCatalogTerms(any())).thenReturn(Map.of());
        when(gameTableRepository.findAll(ArgumentMatchers.<Specification<GameTable>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of()));

        gameTableService.list("/table_tag horror", pageable, "player-1");

        ArgumentCaptor<SearchQuery> captor = ArgumentCaptor.forClass(SearchQuery.class);
        verify(gameTableSearchResolver).resolveCatalogTerms(captor.capture());
        assertThat(captor.getValue().terms()).singleElement().satisfies(term -> {
            assertThat(term.field()).isEqualTo("table_tag");
            assertThat(term.values()).containsExactly("horror");
        });
    }

    /** An empty box is not a criterion: the query the resolver gets has nothing in it to resolve. */
    @Test
    void listWithAnEmptySearchBoxResolvesNothing() {
        Pageable pageable = PageRequest.of(0, 20);
        when(gameTableSearchResolver.resolveCatalogTerms(any())).thenReturn(Map.of());
        when(gameTableRepository.findAll(ArgumentMatchers.<Specification<GameTable>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of()));

        gameTableService.list("   ", pageable, "player-1");

        ArgumentCaptor<SearchQuery> captor = ArgumentCaptor.forClass(SearchQuery.class);
        verify(gameTableSearchResolver).resolveCatalogTerms(captor.capture());
        assertThat(captor.getValue().isEmpty()).isTrue();
    }

    @Test
    void listManagedMapsEveryTableTheRepositoryReturnsForThatMaster() {
        GameTable table = persistedTable("table-5", GameTableStatus.Preparation);
        User primaryUser = persistedUser("primary-1");
        Master primary = new Master(table, primaryUser, MasterType.Primary);
        Pageable pageable = PageRequest.of(0, 20);
        when(gameTableRepository.findByMasterUserId("master-1", pageable)).thenReturn(new PageImpl<>(List.of(table)));
        when(masterService.findByGameTable("table-5")).thenReturn(List.of(primary));
        MasterSummaryResponse primarySummary = new MasterSummaryResponse("primary-1", "Primary One", "Primary");
        when(gameTableMapper.toMasterSummary(primary)).thenReturn(primarySummary);
        GameTableSummaryResponse summary =
                new GameTableSummaryResponse("table-5", "Test", "Preparation", null, null, null, 0, List.of(), false, false, false, false, primarySummary);
        when(gameTableMapper.toSummary(table, 0, primarySummary, List.of(), false, false, false)).thenReturn(summary);

        var result = gameTableService.listManaged("master-1", pageable);

        assertThat(result.content()).containsExactly(summary);
    }

    // ---------------------------------------------------------------- /my/tables and its history

    /**
     * The registration alone never says whether a run is over - it stays {@code Player}
     * forever once accepted. What decides "still mine to see here" is the table's own status, and
     * this fakes the repository just enough to prove the service asks for the right ones: a table
     * that ended is filtered out of /my/tables even though the registration on it never changed.
     */
    @Test
    @DisplayName("/mine no devuelve una mesa Finished ni una Canceled")
    void listMineExcludesFinishedAndCanceledTables() {
        GameTable opened = persistedTable("table-live", GameTableStatus.Opened);
        GameTable finished = persistedTable("table-finished", GameTableStatus.Finished);
        GameTable canceled = persistedTable("table-canceled", GameTableStatus.Canceled);
        Pageable pageable = PageRequest.of(0, 20);
        stubStatusFilteredRegistrations(pageable, opened, finished, canceled);
        stubPrimarylessSummary(opened);

        var result = gameTableService.listMine("player-1", pageable);

        assertThat(result.content()).extracting(GameTableSummaryResponse::id).containsExactly("table-live");
    }

    /** A paused table is frozen, not over - it stays among "mine" and never moves to the history. */
    @Test
    @DisplayName("/mine does return a table in Pause: it is alive, only frozen")
    void listMineIncludesPausedTables() {
        GameTable paused = persistedTable("table-paused", GameTableStatus.Pause);
        Pageable pageable = PageRequest.of(0, 20);
        stubStatusFilteredRegistrations(pageable, paused);
        stubPrimarylessSummary(paused);

        var result = gameTableService.listMine("player-1", pageable);

        assertThat(result.content()).extracting(GameTableSummaryResponse::id).containsExactly("table-paused");
    }

    /** The mirror of the two tests above: the history shows exactly the two endings, nothing else. */
    @Test
    @DisplayName("the history returns Finished and Canceled, and nothing else")
    void listMineHistoryReturnsOnlyTheTwoEndings() {
        GameTable opened = persistedTable("table-still-live", GameTableStatus.Opened);
        GameTable finished = persistedTable("table-done", GameTableStatus.Finished);
        GameTable canceled = persistedTable("table-called-off", GameTableStatus.Canceled);
        Pageable pageable = PageRequest.of(0, 20);
        stubStatusFilteredRegistrations(pageable, opened, finished, canceled);
        when(tableSessionService.summarizeByTables(any(), eq("player-1"))).thenReturn(Map.of());
        when(gameTableMapper.toHistory(any(GameTable.class), any())).thenAnswer(invocation -> {
            GameTable table = invocation.getArgument(0);
            return new GameTableHistoryResponse(
                    table.getId(), table.getName(), table.getStatus().name(), null, null, null,
                    new AttendanceSummaryResponse(0, 0, 0, 0));
        });

        var result = gameTableService.listMineHistory("player-1", pageable);

        assertThat(result.content()).extracting(GameTableHistoryResponse::id)
                .containsExactlyInAnyOrder("table-done", "table-called-off");
    }

    /**
     * The attendance travels with each table's card, resolved for the whole page in one
     * grouped read - {@link TableSessionService#summarizeByTables} and not one {@code summarize}
     * call per row - and {@code Unknown} stays out of the denominator the same way it is kept
     * out everywhere else.
     */
    @Test
    @DisplayName("the history brings each table's attendance in one grouped query, with no Unknown in the denominator")
    void listMineHistoryCarriesEachTablesOwnAttendanceFromOneGroupedRead() {
        GameTable tableOne = persistedTable("table-h1", GameTableStatus.Finished);
        GameTable tableTwo = persistedTable("table-h2", GameTableStatus.Canceled);
        Pageable pageable = PageRequest.of(0, 20);
        stubStatusFilteredRegistrations(pageable, tableOne, tableTwo);
        AttendanceSummaryResponse tableOneAttendance = new AttendanceSummaryResponse(2, 0, 1, 3);
        AttendanceSummaryResponse tableTwoAttendance = new AttendanceSummaryResponse(0, 0, 0, 0);
        when(tableSessionService.summarizeByTables(eq(List.of("table-h1", "table-h2")), eq("player-1")))
                .thenReturn(Map.of("table-h1", tableOneAttendance, "table-h2", tableTwoAttendance));
        when(gameTableMapper.toHistory(tableOne, tableOneAttendance)).thenReturn(new GameTableHistoryResponse(
                "table-h1", "Test", "Finished", null, null, null, tableOneAttendance));
        when(gameTableMapper.toHistory(tableTwo, tableTwoAttendance)).thenReturn(new GameTableHistoryResponse(
                "table-h2", "Test", "Canceled", null, null, null, tableTwoAttendance));

        var result = gameTableService.listMineHistory("player-1", pageable);

        // One call for the whole page, not one per table - the N+1 the contract calls out by name.
        verify(tableSessionService).summarizeByTables(any(), eq("player-1"));
        assertThat(result.content()).extracting(GameTableHistoryResponse::attendance)
                .containsExactlyInAnyOrder(tableOneAttendance, tableTwoAttendance);
        // Table two never had a row recorded (all Unknown) and reads as zero, not as absent.
        assertThat(result.content()).filteredOn(response -> response.id().equals("table-h2"))
                .singleElement()
                .extracting(response -> response.attendance().registered())
                .isEqualTo(0);
    }

    /**
     * A row that never became {@code Player} is a candidate the master has not accepted, and it
     * belongs in neither listing - the repository is asked for {@code Player} on both
     * calls, never {@code Candidate}.
     */
    @Test
    @DisplayName("an actor who was a Candidate and never a Player appears neither in /mine nor in their history")
    void aCandidateWhoNeverBecamePlayerAppearsInNeitherListing() {
        Pageable pageable = PageRequest.of(0, 20);
        when(tableRegistrationRepository.findByUser_IdAndStatusAndGameTable_StatusIn(
                        eq("player-1"), eq(TableRegistrationStatus.Player), any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of()));

        gameTableService.listMine("player-1", pageable);
        gameTableService.listMineHistory("player-1", pageable);

        verify(tableRegistrationRepository, org.mockito.Mockito.times(2))
                .findByUser_IdAndStatusAndGameTable_StatusIn(eq("player-1"), eq(TableRegistrationStatus.Player), any(), eq(pageable));
        verify(tableRegistrationRepository, never())
                .findByUser_IdAndStatusAndGameTable_StatusIn(eq("player-1"), eq(TableRegistrationStatus.Candidate), any(), any());
    }

    /**
     * Fakes the derived query {@code findByUser_IdAndStatusAndGameTable_StatusIn} enough to prove the
     * *service* asks for the right set of table statuses: one Player registration per given table,
     * and the fake filters by whatever status collection the service actually passed - the real
     * derived query itself is proven against MySQL by {@code GameTableHistoryIT}.
     */
    private void stubStatusFilteredRegistrations(Pageable pageable, GameTable... tables) {
        List<TableRegistration> registrations = new java.util.ArrayList<>();
        for (GameTable table : tables) {
            TableRegistration registration = new TableRegistration(table, persistedUser("player-1"), null);
            registration.setStatus(TableRegistrationStatus.Player);
            registrations.add(registration);
        }
        when(tableRegistrationRepository.findByUser_IdAndStatusAndGameTable_StatusIn(
                        eq("player-1"), eq(TableRegistrationStatus.Player), any(), eq(pageable)))
                .thenAnswer(invocation -> {
                    java.util.Collection<GameTableStatus> statuses = invocation.getArgument(2);
                    List<TableRegistration> matching = registrations.stream()
                            .filter(registration -> statuses.contains(registration.getGameTable().getStatus()))
                            .toList();
                    return new PageImpl<>(matching);
                });
    }

    /** /my/tables needs a Primary to map a summary at all; this wires the minimum for one table. */
    private void stubPrimarylessSummary(GameTable table) {
        Master primary = new Master(table, persistedUser("primary-of-" + table.getId()), MasterType.Primary);
        when(masterService.findByGameTable(table.getId())).thenReturn(List.of(primary));
        MasterSummaryResponse primarySummary = new MasterSummaryResponse("primary-of-" + table.getId(), "Primary", "Primary");
        when(gameTableMapper.toMasterSummary(primary)).thenReturn(primarySummary);
        GameTableSummaryResponse summary =
                new GameTableSummaryResponse(table.getId(), "Test", table.getStatus().name(), null, null, null, 0, List.of(), false, false, false, false, primarySummary);
        when(gameTableMapper.toSummary(eq(table), org.mockito.ArgumentMatchers.anyInt(), eq(primarySummary), any(), org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(summary);
    }

    @Test
    void getManagedDetailRejectsSomeoneWhoIsNotAMasterOfThatTable() {
        GameTable table = persistedTable("table-6", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-6")).thenReturn(Optional.of(table));
        when(masterService.canOversee("table-6", "outsider-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.getManagedDetail("table-6", "outsider-1")).isInstanceOf(ForbiddenActionException.class);

        org.mockito.Mockito.verify(gameTableMapper, org.mockito.Mockito.never())
                .toDetail(
                        any(),
                        org.mockito.ArgumentMatchers.anyInt(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        any());
    }

    @Test
    void getManagedDetailReturnsTheTableForItsOwnMaster() {
        GameTable table = persistedTable("table-7", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-7")).thenReturn(Optional.of(table));
        when(masterService.canOversee("table-7", "master-1")).thenReturn(true);
        when(masterService.findByGameTable("table-7")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-7", "Test", null, null, null, TableSections.EMPTY, null, null, "Opened", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        GameTableDetailResponse response = gameTableService.getManagedDetail("table-7", "master-1");

        assertThat(response.id()).isEqualTo("table-7");
    }

    @Test
    void theStatusHistoryOfATableTheReaderIsVetoedFromIsNotFoundNotForbidden() {
        GameTable table = persistedTable("table-8", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-8")).thenReturn(Optional.of(table));
        when(masterService.canOversee("table-8", "vetoed-1")).thenReturn(false);
        when(tableRegistrationRepository.existsByGameTable_IdAndUser_IdAndStatusIn(
                        "table-8", "vetoed-1", List.of(TableRegistrationStatus.Blocked)))
                .thenReturn(true);

        assertThatThrownBy(() -> gameTableService.getStatusHistory("table-8", "vetoed-1"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void theStatusHistoryOfAPublicTableStaysForbiddenForAStranger() {
        GameTable table = persistedTable("table-9", GameTableStatus.Opened);
        when(gameTableRepository.findById("table-9")).thenReturn(Optional.of(table));
        when(masterService.canOversee("table-9", "stranger-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.getStatusHistory("table-9", "stranger-1"))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void getEntityByIdThrowsWhenMissing() {
        when(gameTableRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gameTableService.getEntityById("missing")).isInstanceOf(NotFoundException.class);
    }

    /** Closing a table is what starts the two-week profile window, so it gets a date. */
    @Test
    void finishSealsClosedAt() {
        GameTable table = persistedTable("table-close-1", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-close-1")).thenReturn(Optional.of(table));
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-close-1")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-close-1", "Test", null, null, null, TableSections.EMPTY, null, null, "Finished", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.finish("table-close-1", "primary-1");

        assertThat(table.getClosedAt()).isNotNull();
    }

    @Test
    void cancelSealsClosedAtToo() {
        GameTable table = persistedTable("table-close-2", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-close-2")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-close-2", "primary-1")).thenReturn(true);
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-close-2")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-close-2", "Test", null, null, null, TableSections.EMPTY, null, null, "Canceled", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.cancel("table-close-2", "primary-1", new ChangeTableStatusRequest("se cae"));

        assertThat(table.getClosedAt()).isNotNull();
    }

    /** A table closes once: a later transition never moves the date. */
    @Test
    void closedAtIsNotOverwrittenOnceItIsSet() {
        GameTable table = persistedTable("table-close-3", GameTableStatus.InProgress);
        LocalDateTime original = LocalDateTime.of(2026, 1, 1, 12, 0);
        table.setClosedAt(original);
        when(gameTableRepository.findByIdForUpdate("table-close-3")).thenReturn(Optional.of(table));
        when(userService.getById("primary-1")).thenReturn(persistedUser("primary-1"));
        when(masterService.findByGameTable("table-close-3")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-close-3", "Test", null, null, null, TableSections.EMPTY, null, null, "Finished", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.finish("table-close-3", "primary-1");

        assertThat(table.getClosedAt()).isEqualTo(original);
    }

    @Test
    void updateRewritesTheDraftAndSanitizesItsRichText() {
        GameTable table = persistedTable("table-edit-1", GameTableStatus.Draft);
        when(gameTableRepository.findByIdForUpdate("table-edit-1")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-edit-1", "master-1")).thenReturn(true);
        when(masterService.findByGameTable("table-edit-1")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-edit-1", "Nuevo", null, null, null, TableSections.EMPTY, null, null, "Preparation", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));

        gameTableService.update(
                "table-edit-1",
                new UpdateGameTableRequest(
                        "Nuevo", "<p>Hola</p><script>alert(1)</script>", null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"),
                        null, null, 5, List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null),
                "master-1");

        assertThat(table.getName()).isEqualTo("Nuevo");
        assertThat(table.getDescription()).isEqualTo("<p>Hola</p>");
        assertThat(table.getMaxPlayers()).isEqualTo(5);
    }

    @Test
    void someoneWhoDoesNotRunAnOpenTableCannotEditIt() {
        GameTable table = persistedTable("table-edit-2", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-edit-2")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-edit-2")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-edit-2", "outsider-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.update("table-edit-2", updateRequest(), "outsider-1"))
                .isInstanceOf(ForbiddenActionException.class);
    }

    /**
     * A refusal is only said about a table the actor may see. An outsider editing a draft, which nobody
     * outside it was shown, gets exactly what an id nobody ever used gets - a 403 would tell them it is there.
     */
    @Test
    void anOutsiderEditingADraftIsToldItIsNotThere() {
        GameTable table = persistedTable("table-edit-3", GameTableStatus.Draft);
        when(gameTableRepository.findByIdForUpdate("table-edit-3")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-edit-3")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-edit-3", "outsider-1")).thenReturn(false);
        when(masterService.canOversee("table-edit-3", "outsider-1")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.update("table-edit-3", updateRequest(), "outsider-1"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Table not found: table-edit-3");
    }

    /** Same for the Primary's own transitions: a vetoed reader is refused as if the table were not there. */
    @Test
    void aVetoedPlayerStartingTheTableIsToldItIsNotThere() {
        GameTable table = persistedTable("table-veto-start", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-veto-start")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-veto-start")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.existsByGameTable_IdAndUser_IdAndStatusIn(
                "table-veto-start", "vetoed-1", List.of(TableRegistrationStatus.Blocked))).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.start("table-veto-start", "vetoed-1"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Table not found: table-veto-start");
    }

    /** Past Preparation people applied on the strength of what the table says. */
    @Test
    void anOpenedTableIsNoLongerItsMastersToRewrite() {
        GameTable table = persistedTable("table-edit-3", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-edit-3")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-edit-3", "master-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.update("table-edit-3", updateRequest(), "master-1"))
                .isInstanceOf(ConflictException.class);
    }

    /**
     * A table sent to review is being read by somebody else, and moving it while they read is
     * how a reviewer approves something that no longer exists.
     */
    @Test
    @DisplayName("a table sent to review is no longer edited by its master")
    void aTableAwaitingReviewIsNoLongerItsMastersToRewrite() {
        GameTable table = persistedTable("table-in-review", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-in-review")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-in-review", "master-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.update("table-in-review", updateRequest(), "master-1"))
                .isInstanceOf(ConflictException.class);
    }

    /** Sending it is the act that makes the table exist for anybody else. */
    @Test
    @DisplayName("sending to review moves the draft to Preparation")
    void submittingADraftSendsItToReview() {
        GameTable table = persistedTable("table-draft", GameTableStatus.Draft);
        when(gameTableRepository.findByIdForUpdate("table-draft")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-draft", "master-1")).thenReturn(true);
        when(masterService.findByGameTable("table-draft")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-draft", "Test", null, null, null, TableSections.EMPTY, null, null, "Preparation", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));
        when(tableCatalogService.findLinks("table-draft")).thenReturn(runnableLinks());
        when(tableScheduleService.findByTable("table-draft"))
                .thenReturn(List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))));

        gameTableService.submitForReview("table-draft", "master-1");

        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Preparation);
    }

    /**
     * The draft an approved request to open a table creates has a name and nothing else, and it cannot
     * reach a reviewer like that: sending it checks the stored table the way editing checks the request.
     */
    @Test
    void aBareDraftCannotBeSentToReview() {
        GameTable table = persistedTable("table-bare", GameTableStatus.Draft);
        when(gameTableRepository.findByIdForUpdate("table-bare")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-bare", "master-1")).thenReturn(true);
        when(tableCatalogService.findLinks("table-bare")).thenReturn(Map.of(
                CatalogType.SYSTEMS, List.of(), CatalogType.TAGS, List.of(), CatalogType.PLATFORMS, List.of()));

        assertThatThrownBy(() -> gameTableService.submitForReview("table-bare", "master-1"))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(exception -> ((InvalidRequestException) exception).getErrorCode())
                .isEqualTo("TABLE_NEEDS_SYSTEM");
        assertThat(table.getStatus()).isEqualTo(GameTableStatus.Draft);
    }

    /** A table sent back for changes is checked the same way before it goes back to review. */
    @Test
    void aTableWithoutAnAgendaCannotBeResubmitted() {
        GameTable table = persistedTable("table-back", GameTableStatus.ChangesRequested);
        when(gameTableRepository.findByIdForUpdate("table-back")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-back", "master-1")).thenReturn(true);
        when(tableCatalogService.findLinks("table-back")).thenReturn(runnableLinks());
        when(tableScheduleService.findByTable("table-back")).thenReturn(List.of());

        assertThatThrownBy(() -> gameTableService.resubmit("table-back", "master-1"))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(exception -> ((InvalidRequestException) exception).getErrorCode())
                .isEqualTo("TABLE_NEEDS_SCHEDULE");
        assertThat(table.getStatus()).isEqualTo(GameTableStatus.ChangesRequested);
    }

    /**
     * Approving a request to open a table hands the requester a draft they run as its Primary - and
     * nothing else: no role is granted, because the role means creating tables of one's own.
     */
    @Test
    void aDraftCreatedForSomebodyIsTheirsAsPrimaryWithoutAnyRole() {
        User owner = persistedUser("player-1");
        when(userService.getById("player-1")).thenReturn(owner);
        when(gameTableRepository.save(any(GameTable.class))).thenAnswer(invocation -> {
            GameTable saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", "table-new");
            return saved;
        });

        String id = gameTableService.createDraftFor("player-1", "La cripta");

        assertThat(id).isEqualTo("table-new");
        ArgumentCaptor<GameTable> saved = ArgumentCaptor.forClass(GameTable.class);
        verify(gameTableRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("La cripta");
        assertThat(saved.getValue().getStatus()).isEqualTo(GameTableStatus.Draft);
        assertThat(saved.getValue().getCreatedBy()).isSameAs(owner);
        verify(masterService).createPrimary(saved.getValue(), owner);
        // No catalogs, no agenda: those are the master's to write before sending it to review.
        verifyNoInteractions(tableCatalogService, tableScheduleService);
    }

    /** One accepted value per catalog: what a table needs before it can go to review. */
    private static Map<CatalogType, List<CatalogValueResponse>> runnableLinks() {
        return Map.of(
                CatalogType.SYSTEMS, List.of(new CatalogValueResponse("system-1", "S", "Accepted", null, null)),
                CatalogType.TAGS, List.of(new CatalogValueResponse("tag-1", "T", "Accepted", null, null)),
                CatalogType.PLATFORMS, List.of(new CatalogValueResponse("platform-1", "P", "Accepted", null, null)));
    }

    /** Only once: what is already in the queue cannot be filed again. */
    @Test
    void cannotSendATableThatIsNotADraftToReview() {
        GameTable table = persistedTable("table-sent", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-sent")).thenReturn(Optional.of(table));
        when(masterService.isPrimaryOf("table-sent", "master-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.submitForReview("table-sent", "master-1"))
                .isInstanceOf(ConflictException.class);
    }

    /** Each slot carries its own length, so one table can run two different ones. */
    @Test
    @DisplayName("the schedule travels whole, each slot with its own duration")
    void updateSendsEachSlotWithItsOwnDuration() {
        GameTable table = persistedTable("table-edit-4", GameTableStatus.Draft);
        when(gameTableRepository.findByIdForUpdate("table-edit-4")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-edit-4", "master-1")).thenReturn(true);
        when(masterService.findByGameTable("table-edit-4")).thenReturn(List.of());
        when(anyDetailMapping())
                .thenReturn(new GameTableDetailResponse(
                        "table-edit-4", "Test", null, null, null, TableSections.EMPTY, null, null, "Preparation", null, 0, null, null,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null));
        List<TableScheduleEntry> agenda = List.of(
                new TableScheduleEntry(Weekday.Tuesday, LocalTime.of(20, 0), LocalTime.of(3, 0)),
                new TableScheduleEntry(Weekday.Saturday, LocalTime.of(15, 0), LocalTime.of(6, 0)));

        gameTableService.update(
                "table-edit-4",
                new UpdateGameTableRequest(
                        "Test", null, null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null, null, agenda, null),
                "master-1");

        // The agenda travels whole, each slot with its own length: three hours midweek and six
        // on a Saturday is one table, and it used to be a table that had to lie about one of the two.
        verify(tableScheduleService).replace(table, agenda, "master-1");
    }

    // --- The admin reads and rewrites somebody else's table, and its masters are told ---

    /** The admin's door is for the table that is already open or running and needs correcting. */
    @Test
    @DisplayName("an admin rewrites an open table and the notifier is handed exactly what changed")
    void anAdminRewritesAnOpenTableAndTheNotifierIsHandedWhatChanged() {
        GameTable table = persistedTable("table-admin-edit", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-admin-edit")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-admin-edit", TableRegistrationStatus.Player)).thenReturn(2L);
        when(tableScheduleService.replace(eq(table), any(), eq("admin-1"))).thenReturn(true);
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-edit", "Opened"));

        gameTableService.adminUpdate("table-admin-edit", runnableUpdate("Corregida", 4), "admin-1");

        assertThat(table.getName()).isEqualTo("Corregida");
        assertThat(table.getMaxPlayers()).isEqualTo(4);
        // Exactly the fields that differ, in a stable order, with the agenda last because the schedule
        // service is the one that knows whether it moved. The description, permitted and requirements
        // were null and stay null, so they are not reported.
        verify(tableChangeNotifier).announceEdit(
                table, "admin-1", List.of("name", "maxPlayers", "systems", "tags", "platforms", "schedule"));
    }

    @Test
    @DisplayName("an admin edit that changes nothing hands the notifier an empty list, which tells nobody")
    void anAdminEditThatChangesNothingReportsNoChanges() {
        GameTable table = persistedTable("table-admin-same", GameTableStatus.Opened);
        table.setName("Same");
        when(gameTableRepository.findByIdForUpdate("table-admin-same")).thenReturn(Optional.of(table));
        when(tableCatalogService.findLinks("table-admin-same")).thenReturn(Map.of(
                CatalogType.SYSTEMS, List.of(new CatalogValueResponse("system-1", "S", "Accepted", null, null)),
                CatalogType.TAGS, List.of(new CatalogValueResponse("tag-1", "T", "Accepted", null, null)),
                CatalogType.PLATFORMS, List.of(new CatalogValueResponse("platform-1", "P", "Accepted", null, null))));
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-same", "Opened"));

        gameTableService.adminUpdate("table-admin-same", runnableUpdate("Same", null), "admin-1");

        verify(tableChangeNotifier).announceEdit(table, "admin-1", List.of());
    }

    @Test
    @DisplayName("a description that only differs by markup the sanitizer strips is not reported as changed")
    void aDescriptionTheSanitizerNormalizesIsNotReported() {
        GameTable table = persistedTable("table-admin-html", GameTableStatus.Opened);
        table.setName("Same");
        table.setDescription("<p>Hola</p>");
        when(gameTableRepository.findByIdForUpdate("table-admin-html")).thenReturn(Optional.of(table));
        when(tableCatalogService.findLinks("table-admin-html")).thenReturn(Map.of(
                CatalogType.SYSTEMS, List.of(new CatalogValueResponse("system-1", "S", "Accepted", null, null)),
                CatalogType.TAGS, List.of(new CatalogValueResponse("tag-1", "T", "Accepted", null, null)),
                CatalogType.PLATFORMS, List.of(new CatalogValueResponse("platform-1", "P", "Accepted", null, null))));
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-html", "Opened"));
        UpdateGameTableRequest request = new UpdateGameTableRequest(
                "Same", "<p>Hola</p><script>alert(1)</script>", null, null, null, List.of("system-1"), List.of("tag-1"),
                List.of("platform-1"), null, null, null,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);

        gameTableService.adminUpdate("table-admin-html", request, "admin-1");

        verify(tableChangeNotifier).announceEdit(table, "admin-1", List.of());
    }

    /**
     * R1 asks what the people running the table are committed to, and TableScheduleService
     * measures every master. The admin is passed as the actor only so the refusal can say that the week
     * that collides is a master's, not theirs.
     */
    @Test
    @DisplayName("the admin's new agenda is handed over with the admin as the actor, not as somebody committed")
    void theAdminsAgendaIsMeasuredAgainstTheMastersWithTheAdminAsTheActor() {
        GameTable table = persistedTable("table-admin-agenda", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-admin-agenda")).thenReturn(Optional.of(table));
        when(masterService.findByGameTable("table-admin-agenda"))
                .thenReturn(List.of(new Master(table, persistedUser("primary-2"), MasterType.Primary)));
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-agenda", "InProgress"));

        gameTableService.adminUpdate("table-admin-agenda", runnableUpdate("Mesa", null), "admin-1");

        verify(tableScheduleService).replace(eq(table), any(), eq("admin-1"));
    }

    /** Nobody is removed to make a number fit: which player leaves is a person's call. */
    @Test
    void anAdminCannotShrinkATableBelowThePlayersItAlreadyHas() {
        GameTable table = persistedTable("table-admin-cap", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-admin-cap")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-admin-cap", TableRegistrationStatus.Player)).thenReturn(5L);

        assertThatThrownBy(() -> gameTableService.adminUpdate("table-admin-cap", runnableUpdate("Mesa", 3), "admin-1"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.CAPACITY_BELOW_PLAYERS);
        verify(tableChangeNotifier, never()).announceEdit(any(), any(), any());
    }

    /**
     * Lowering the capacity to exactly the players already in fills the table the way accepting the last
     * candidate does: the remaining candidates are turned down and the search for players stops, through
     * the one place that defines that effect.
     */
    @ParameterizedTest
    @EnumSource(value = GameTableStatus.class, names = {"Opened", "InProgress"})
    void loweringTheCapacityToThePlayersAlreadyInFillsTheTable(GameTableStatus status) {
        GameTable table = persistedTable("table-admin-fill", status);
        when(gameTableRepository.findByIdForUpdate("table-admin-fill")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-admin-fill", TableRegistrationStatus.Player)).thenReturn(3L);
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-fill", status.name()));

        gameTableService.adminUpdate("table-admin-fill", runnableUpdate("Mesa", 3), "admin-1");

        assertThat(table.getMaxPlayers()).isEqualTo(3);
        verify(registrationService).onSeatsFilled(table);
    }

    /** A capacity that still leaves a seat free changes nothing for the candidates or the search. */
    @Test
    void loweringTheCapacityWhileThereIsStillRoomLeavesTheCandidatesAlone() {
        GameTable table = persistedTable("table-admin-room", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-admin-room")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-admin-room", TableRegistrationStatus.Player)).thenReturn(2L);
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-room", "InProgress"));

        gameTableService.adminUpdate("table-admin-room", runnableUpdate("Mesa", 3), "admin-1");

        verify(registrationService, never()).onSeatsFilled(any());
    }

    /** A table that takes no applications has no candidates to turn down, so a full capacity there fills nothing. */
    @Test
    void aFullCapacityOnAPausedTableFillsNothing() {
        GameTable table = persistedTable("table-admin-paused", GameTableStatus.Pause);
        when(gameTableRepository.findByIdForUpdate("table-admin-paused")).thenReturn(Optional.of(table));
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-admin-paused", TableRegistrationStatus.Player)).thenReturn(3L);
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-paused", "Pause"));

        gameTableService.adminUpdate("table-admin-paused", runnableUpdate("Mesa", 3), "admin-1");

        verify(registrationService, never()).onSeatsFilled(any());
    }

    /** A finished, cancelled or removed table is a record of what happened; nobody rewrites it. */
    @Test
    void aClosedTableIsNotRewrittenEvenByAnAdmin() {
        GameTable table = persistedTable("table-admin-closed", GameTableStatus.Finished);
        when(gameTableRepository.findByIdForUpdate("table-admin-closed")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.adminUpdate("table-admin-closed", runnableUpdate("Mesa", null), "admin-1"))
                .isInstanceOf(ConflictException.class);
    }

    /** The same reservation rule as approving it: a review is not edited out from under a colleague. */
    @Test
    void aTableInReviewReservedByAnotherAdminIsNotRewritten() {
        GameTable table = claimedBy(persistedTable("table-admin-claimed", GameTableStatus.Preparation), persistedUser("admin-2"));
        when(gameTableRepository.findByIdForUpdate("table-admin-claimed")).thenReturn(Optional.of(table));

        assertThatThrownBy(() -> gameTableService.adminUpdate("table-admin-claimed", runnableUpdate("Mesa", null), "admin-1"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.ITEM_ALREADY_CLAIMED);
    }

    @Test
    void pausingATableDirectlyAnnouncesItWithNobodyExcludedButTheActor() {
        GameTable table = persistedTable("table-admin-pause", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-admin-pause")).thenReturn(Optional.of(table));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(anyDetailMapping()).thenReturn(detailOf("table-admin-pause", "Pause"));

        gameTableService.pauseDirect("table-admin-pause", "admin-1", new ChangeTableStatusRequest("Conflicto entre jugadores"));

        verify(tableChangeNotifier).announceTransition(table, NotificationType.TablePaused, "admin-1", null);
    }

    @Test
    void cancellingAnnouncesItWhoeverDidIt() {
        GameTable own = persistedTable("table-cancel-own", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-cancel-own")).thenReturn(Optional.of(own));
        when(masterService.isPrimaryOf("table-cancel-own", "primary-4")).thenReturn(true);
        when(userService.getById(anyString())).thenAnswer(invocation -> persistedUser(invocation.getArgument(0)));
        when(anyDetailMapping()).thenReturn(detailOf("table-cancel-own", "Canceled"));

        gameTableService.cancel("table-cancel-own", "primary-4", new ChangeTableStatusRequest("Ya no puedo dirigirla"));

        verify(tableChangeNotifier).announceTransition(own, NotificationType.TableCanceled, "primary-4", null);

        GameTable other = persistedTable("table-cancel-admin", GameTableStatus.Opened);
        when(gameTableRepository.findByIdForUpdate("table-cancel-admin")).thenReturn(Optional.of(other));
        when(userService.loadAuthSnapshot("admin-1")).thenReturn(adminSnapshot("admin-1"));

        gameTableService.cancel("table-cancel-admin", "admin-1", new ChangeTableStatusRequest("Incumple las reglas"));

        verify(tableChangeNotifier).announceTransition(other, NotificationType.TableCanceled, "admin-1", null);
    }

    @Test
    void finishingATableAnnouncesItToTheOthersJoinedToIt() {
        GameTable table = persistedTable("table-finish", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-finish")).thenReturn(Optional.of(table));
        when(userService.getById("primary-7")).thenReturn(persistedUser("primary-7"));
        when(anyDetailMapping()).thenReturn(detailOf("table-finish", "Finished"));

        gameTableService.finish("table-finish", "primary-7");

        verify(tableChangeNotifier).announceTransition(table, NotificationType.TableFinished, "primary-7", null);
    }

    /** The masters are read before the removal marks them gone, or there would be nobody left to tell. */
    @Test
    void removingATableTellsTheMastersItHad() {
        GameTable table = persistedTable("table-admin-delete", GameTableStatus.Preparation);
        when(gameTableRepository.findByIdForUpdate("table-admin-delete")).thenReturn(Optional.of(table));
        when(userService.loadAuthSnapshot("admin-1")).thenReturn(adminSnapshot("admin-1"));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        List<Master> masters = List.of(new Master(table, persistedUser("primary-6"), MasterType.Primary));
        when(masterService.findByGameTable("table-admin-delete")).thenReturn(masters);

        gameTableService.delete("table-admin-delete", "admin-1");

        verify(tableChangeNotifier).announceDeleted(table, "admin-1", masters);
    }

    // ------------------------------------------------------------------ looking for players

    @Test
    void aMasterTurnsTheSearchOnAndOffOnARunningTable() {
        GameTable table = persistedTable("table-seek-1", GameTableStatus.InProgress);
        table.setMaxPlayers(4);
        when(gameTableRepository.findByIdForUpdate("table-seek-1")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-seek-1", "master-1")).thenReturn(true);
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-seek-1", TableRegistrationStatus.Player)).thenReturn(3L);
        when(masterService.findByGameTable("table-seek-1")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-seek-1", "InProgress"));

        gameTableService.setSeekingPlayers("table-seek-1", new SetSeekingPlayersRequest(true), "master-1");
        assertThat(table.isSeekingPlayers()).isTrue();
        assertThat(table.acceptsApplications()).isTrue();

        gameTableService.setSeekingPlayers("table-seek-1", new SetSeekingPlayersRequest(false), "master-1");
        assertThat(table.isSeekingPlayers()).isFalse();
    }

    @Test
    void settingTheSearchTwiceToTheSameValueChangesNothing() {
        GameTable table = persistedTable("table-seek-2", GameTableStatus.InProgress);
        table.setSeekingPlayers(true);
        when(gameTableRepository.findByIdForUpdate("table-seek-2")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-seek-2", "master-1")).thenReturn(true);
        when(masterService.findByGameTable("table-seek-2")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-seek-2", "InProgress"));

        gameTableService.setSeekingPlayers("table-seek-2", new SetSeekingPlayersRequest(true), "master-1");

        assertThat(table.isSeekingPlayers()).isTrue();
        verify(tableStatusChangeRepository, never()).save(any(TableStatusChange.class));
    }

    /** The table is locked first, and then only somebody who runs it may look for players. */
    @Test
    void anOutsiderCannotLookForPlayers() {
        GameTable table = persistedTable("table-seek-3", GameTableStatus.InProgress);
        when(gameTableRepository.findByIdForUpdate("table-seek-3")).thenReturn(Optional.of(table));
        when(gameTableRepository.findById("table-seek-3")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-seek-3", "stranger")).thenReturn(false);

        assertThatThrownBy(() -> gameTableService.setSeekingPlayers("table-seek-3", new SetSeekingPlayersRequest(true), "stranger"))
                .isInstanceOf(ForbiddenActionException.class);
        assertThat(table.isSeekingPlayers()).isFalse();
    }

    @ParameterizedTest
    // Deleted is a 404 before any status check, so it is not a case of this rule.
    @EnumSource(value = GameTableStatus.class, names = {"InProgress", "Deleted"}, mode = EnumSource.Mode.EXCLUDE)
    void theSearchOnlyExistsOnATableInProgress(GameTableStatus status) {
        GameTable table = persistedTable("table-seek-4", status);
        when(gameTableRepository.findByIdForUpdate("table-seek-4")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-seek-4", "master-1")).thenReturn(true);

        assertThatThrownBy(() -> gameTableService.setSeekingPlayers("table-seek-4", new SetSeekingPlayersRequest(true), "master-1"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", "CONFLICT");
        assertThat(table.isSeekingPlayers()).isFalse();
    }

    @Test
    void theSearchCannotBeTurnedOnOnAFullTable() {
        GameTable table = persistedTable("table-seek-5", GameTableStatus.InProgress);
        table.setMaxPlayers(4);
        when(gameTableRepository.findByIdForUpdate("table-seek-5")).thenReturn(Optional.of(table));
        when(masterService.isMasterOf("table-seek-5", "master-1")).thenReturn(true);
        when(tableRegistrationRepository.countByGameTable_IdAndStatus("table-seek-5", TableRegistrationStatus.Player)).thenReturn(4L);

        assertThatThrownBy(() -> gameTableService.setSeekingPlayers("table-seek-5", new SetSeekingPlayersRequest(true), "master-1"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.TABLE_FULL);
        assertThat(table.isSeekingPlayers()).isFalse();
    }

    /** Pausing, finishing and canceling all leave {@code InProgress}, and the search does not outlive it. */
    @Test
    void everyWayOutOfInProgressTurnsTheSearchOff() {
        GameTable requested = persistedTable("table-seek-6", GameTableStatus.InProgress);
        requested.setSeekingPlayers(true);
        when(gameTableRepository.findByIdForUpdate("table-seek-6")).thenReturn(Optional.of(requested));
        when(masterService.isMasterOf("table-seek-6", "master-1")).thenReturn(true);
        when(userService.getById("master-1")).thenReturn(persistedUser("master-1"));
        when(masterService.findByGameTable("table-seek-6")).thenReturn(List.of());
        when(anyDetailMapping()).thenReturn(detailOf("table-seek-6", "PauseRequested"));
        gameTableService.markPauseRequested("table-seek-6", "master-1");
        assertThat(requested.isSeekingPlayers()).isFalse();

        GameTable paused = persistedTable("table-seek-7", GameTableStatus.InProgress);
        paused.setSeekingPlayers(true);
        when(gameTableRepository.findByIdForUpdate("table-seek-7")).thenReturn(Optional.of(paused));
        when(userService.getById("admin-1")).thenReturn(persistedUser("admin-1"));
        when(masterService.findByGameTable("table-seek-7")).thenReturn(List.of());
        gameTableService.pauseDirect("table-seek-7", "admin-1", new ChangeTableStatusRequest("Because"));
        assertThat(paused.isSeekingPlayers()).isFalse();

        GameTable finished = persistedTable("table-seek-8", GameTableStatus.InProgress);
        finished.setSeekingPlayers(true);
        when(gameTableRepository.findByIdForUpdate("table-seek-8")).thenReturn(Optional.of(finished));
        when(masterService.findByGameTable("table-seek-8")).thenReturn(List.of());
        gameTableService.finish("table-seek-8", "master-1");
        assertThat(finished.isSeekingPlayers()).isFalse();

        GameTable canceled = persistedTable("table-seek-9", GameTableStatus.InProgress);
        canceled.setSeekingPlayers(true);
        when(gameTableRepository.findByIdForUpdate("table-seek-9")).thenReturn(Optional.of(canceled));
        when(masterService.findByGameTable("table-seek-9")).thenReturn(List.of());
        when(userService.loadAuthSnapshot("admin-1")).thenReturn(adminSnapshot("admin-1"));
        gameTableService.cancel("table-seek-9", "admin-1", new ChangeTableStatusRequest("Because"));
        assertThat(canceled.isSeekingPlayers()).isFalse();
    }

    /** What every rewrite in these tests sends: the three catalogs and an agenda, as a table requires. */
    private UpdateGameTableRequest runnableUpdate(String name, @Nullable Integer maxPlayers) {
        return new UpdateGameTableRequest(
                name, null, null, null, null, List.of("system-1"), List.of("tag-1"), List.of("platform-1"), null, null, maxPlayers,
                List.of(new TableScheduleEntry(Weekday.Friday, LocalTime.of(20, 0), LocalTime.of(3, 0))), null);
    }

    private static UserAuthSnapshot adminSnapshot(String id) {
        return new UserAuthSnapshot(id, UserStatus.Allowed, Set.of("Admin"));
    }

    private GameTableDetailResponse detailOf(String id, String status) {
        return new GameTableDetailResponse(
                id, "Test", null, null, null, TableSections.EMPTY, null, null, status, null, 0, null, null,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, false, false, false, false, null);
    }

    /**
     * A bare request, on purpose: the two tests that use it are refused before the draft is looked at
     * - permission and status come first - and that ordering is part of what they assert.
     */
    private UpdateGameTableRequest updateRequest() {
        return new UpdateGameTableRequest("Test", null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private GameTable persistedTable(String id, GameTableStatus status) {
        GameTable table = new GameTable("Test table", persistedUser("creator-of-" + id));
        ReflectionTestUtils.setField(table, "id", id);
        table.setStatus(status);
        return table;
    }

    private User persistedUser(String id) {
        User user = new User("discord-" + id, "name-" + id);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    /**
     * Puts the table in an admin's hands. In production this is written by {@code QueueService}
     * under the table's row lock; here it is the arrangement of the three tests that are about who
     * holds what. Resolving does <b>not</b> require it - see {@link #approvesATableNobodyClaimed}.
     */
    private static GameTable claimedBy(GameTable table, User admin) {
        table.claim(admin, LocalDateTime.now());
        return table;
    }

    /**
     * toDetail now takes the agenda, the three catalogs and the sanitized rich text as well, and none
     * of those are what any test here is about: stubbing them one matcher at a time would put ten
     * any() calls in every arrangement and hide the line that matters.
     */
    private GameTableDetailResponse anyDetailMapping() {
        return gameTableMapper.toDetail(
                any(GameTable.class),
                org.mockito.ArgumentMatchers.anyInt(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.anyBoolean(),
                any());
    }
}
