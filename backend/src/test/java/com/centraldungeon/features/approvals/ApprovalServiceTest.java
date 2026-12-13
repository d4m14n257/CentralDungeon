package com.centraldungeon.features.approvals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.centraldungeon.features.approvals.dto.ApprovalRequestDetailResponse;
import com.centraldungeon.common.exception.ConflictException;
import com.centraldungeon.features.registrations.RegistrationSubject;
import com.centraldungeon.features.registrations.dto.BanRequestResponse;
import com.centraldungeon.common.exception.ForbiddenActionException;
import com.centraldungeon.common.exception.InvalidRequestException;
import com.centraldungeon.common.exception.NotFoundException;
import com.centraldungeon.common.security.CurrentUser;
import com.centraldungeon.features.notifications.NotificationService;
import com.centraldungeon.features.notifications.NotificationType;
import com.centraldungeon.features.tables.dto.ChangeTableStatusRequest;
import com.centraldungeon.features.users.PlatformRole;
import com.centraldungeon.features.users.User;
import com.centraldungeon.features.users.UserRepository;
import com.centraldungeon.features.users.UserRoleRepository;
import com.centraldungeon.features.users.UserRoleService;
import com.centraldungeon.features.users.UserService;
import com.centraldungeon.features.users.UserStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Every rule of the single approval mechanism, one test each.
 *
 * <p>Two of them are what the feature is actually about and the rest exists so they cannot be broken
 * quietly:
 *
 * <ul>
 *   <li><b>The referenced entity is validated before the insert</b>. There is no foreign key
 *       behind those two columns, so this test is the only thing standing between the application and
 *       a row pointing at nothing. Its twin at resolution time is here too, and so is the sweep's
 *       test, next door in {@code ApprovalOrphanCheckServiceTest} - the polymorphic reference costs three things,
 *       and this file covers two of them.</li>
 *   <li><b>Approving a MasterGrant goes through {@code UserRoleService}</b> and not through a second
 *       path writing the same row. Asserted as a call with the exact arguments, because "the person
 *       ends up with the role" would also pass if the service grew its own way of granting it - which
 *       is the failure this test is there to prevent.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApprovalServiceTest {

    private static final CurrentUser REQUESTER = new CurrentUser("user-1", Set.of("Player"));

    private static final CurrentUser ADMIN = new CurrentUser("admin-1", Set.of("Admin"));

    private static final String WHY = "Quiero dirigir una mesa de terror";

    private static final String NOTE = "Tiene karma de sobra y dos mesas jugadas";

    private static final String TABLE_NAME = "La cripta del terror";

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20);

    @Mock
    private ApprovalRequestRepository approvalRequestRepository;

    @Mock
    private ApprovalEntityResolver entityResolver;

    /** The pause's effect, approved and rejected alike - never written in ApprovalService. */
    @Mock
    private com.centraldungeon.features.tables.GameTableService gameTableService;

    /** The veto's effect - the one place `Blocked` is written. */
    @Mock
    private com.centraldungeon.features.registrations.RegistrationService registrationService;

    /** Answers who is a table's Primary, for the one type an admin does not resolve. */
    @Mock
    private com.centraldungeon.features.tables.MasterService masterService;

    @Mock
    private UserService userService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserRoleRepository userRoleRepository;

    @Mock
    private UserRoleService userRoleService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private com.centraldungeon.features.tables.TableVisibilityService tableVisibilityService;

    private final ApprovalMapper approvalMapper = Mappers.getMapper(ApprovalMapper.class);

    private ApprovalService service() {
        return new ApprovalService(
                approvalRequestRepository,
                entityResolver,
                userService,
                userRepository,
                userRoleRepository,
                userRoleService,
                notificationService,
                gameTableService,
                registrationService,
                masterService,
                approvalMapper,
                tableVisibilityService);
    }

    // ----------------------------------------------------------------- submit

    @Test
    void itOpensThePendingRequestPointingAtWhoAsked() {
        User requester = allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(true);
        when(approvalRequestRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        ApprovalRequestDetailResponse response = service().submit(ApprovalRequestType.TableOpen, WHY, TABLE_NAME, REQUESTER);

        assertThat(response.status()).isEqualTo("Pending");
        assertThat(response.type()).isEqualTo("TableOpen");
        assertThat(response.justification()).isEqualTo(WHY);
        assertThat(response.requestedByName()).isEqualTo(requester.getDiscordUsername());
        // (d) of the contract: TableOpen asks for a table that does not exist yet, and both columns
        // are NOT NULL, so the request points at the person who made it.
        assertThat(response.entityType()).isEqualTo("user");
        assertThat(response.entityId()).isEqualTo("user-1");
        assertThat(response.resolvedAt()).isNull();
        assertThat(response.resolutionNote()).isNull();
        // A request is born unreserved. Only the shared tray writes those two columns.
        assertThat(response.claimedByName()).isNull();
        assertThat(response.proposedTableName()).isEqualTo(TABLE_NAME);
    }

    /** The draft an approval creates needs a name from the start, so a request without one is refused. */
    @Test
    void aTableOpenWithoutATableNameIsRefused() {
        allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(true);

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.TableOpen, WHY, "   ", REQUESTER))
                .isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode")
                .isEqualTo("TABLE_NAME_REQUIRED");

        verify(approvalRequestRepository, never()).save(any());
    }

    /** Somebody holding the role creates their own tables: asking for one is refused, not queued. */
    @Test
    void askingForASingleTableWhileHoldingTheRoleIsAConflict() {
        allowedRequester();
        when(userRoleRepository.findActiveRoleNames("user-1")).thenReturn(Set.of("Player", "Master"));

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.TableOpen, WHY, TABLE_NAME, REQUESTER))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.MASTER_ROLE_ALREADY_HELD);

        verify(approvalRequestRepository, never()).save(any());
    }

    /** Only a TableOpen carries a name: on any other type the field is dropped, not stored. */
    @Test
    void anotherTypeStoresNoTableName() {
        allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(true);
        when(approvalRequestRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        assertThat(service().submit(ApprovalRequestType.General, WHY, TABLE_NAME, REQUESTER).proposedTableName())
                .isNull();
    }

    /** The whole polymorphic-reference rule at the writing end: the reference is checked, and it is checked <em>first</em>. */
    @Test
    void itValidatesTheReferencedEntityBeforeInserting() {
        allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(false);

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.General, WHY, null, REQUESTER))
                .isInstanceOf(NotFoundException.class);

        verify(approvalRequestRepository, never()).save(any());
    }

    @Test
    void submittingNotifiesNobody() {
        allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(true);
        when(approvalRequestRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        service().submit(ApprovalRequestType.General, WHY, null, REQUESTER);

        // Admin work items are not duplicated as notifications. The tray shows them; one
        // notification per request would be a copy of what the tray already shows.
        verifyNoInteractions(notificationService);
    }

    @Test
    void aSecondPendingRequestOfTheSameTypeIsAConflict() {
        allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(true);
        when(approvalRequestRepository.existsByRequestTypeAndRequestedBy_IdAndStatus(
                        ApprovalRequestType.General, "user-1", ApprovalStatus.Pending))
                .thenReturn(true);

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.General, WHY, null, REQUESTER))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUEST_ALREADY_PENDING);

        verify(approvalRequestRepository, never()).save(any());
    }

    /** One pending per type, not one per person: asking for two different things at once is legitimate. */
    @Test
    void aPendingRequestOfAnotherTypeDoesNotBlockIt() {
        allowedRequester();
        when(entityResolver.exists("user", "user-1")).thenReturn(true);
        when(approvalRequestRepository.existsByRequestTypeAndRequestedBy_IdAndStatus(
                        ApprovalRequestType.MasterGrant, "user-1", ApprovalStatus.Pending))
                .thenReturn(true);
        when(approvalRequestRepository.existsByRequestTypeAndRequestedBy_IdAndStatus(
                        ApprovalRequestType.General, "user-1", ApprovalStatus.Pending))
                .thenReturn(false);
        when(approvalRequestRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        assertThat(service().submit(ApprovalRequestType.General, WHY, null, REQUESTER).status()).isEqualTo("Pending");
    }

    @Test
    void askingForTheMasterRoleWhileHoldingItIsAConflict() {
        allowedRequester();
        when(userRoleRepository.findActiveRoleNames("user-1")).thenReturn(Set.of("Player", "Master"));

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.MasterGrant, WHY, null, REQUESTER))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.MASTER_ROLE_ALREADY_HELD);

        // And not as a request an admin has to read to discover it was never needed.
        verify(approvalRequestRepository, never()).save(any());
    }

    @Test
    void askingForTheMasterRoleWithoutItOpensTheRequest() {
        allowedRequester();
        when(userRoleRepository.findActiveRoleNames("user-1")).thenReturn(Set.of("Player"));
        when(entityResolver.exists("user", "user-1")).thenReturn(true);
        when(approvalRequestRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        assertThat(service().submit(ApprovalRequestType.MasterGrant, WHY, null, REQUESTER).type())
                .isEqualTo("MasterGrant");
    }

    @Test
    void aBlockedAccountOpensNoRequests() {
        User blocked = allowedRequester();
        blocked.setStatus(UserStatus.Blocked);

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.General, WHY, null, REQUESTER))
                .isInstanceOf(ForbiddenActionException.class);

        verify(approvalRequestRepository, never()).save(any());
    }

    // ------------------------------------------------------- approve / reject

    /**
     * The sentence this whole feature is for: "an admin approves it and the role is granted by
     * {@code UserRoleService}, not by a second path that does the same thing".
     */
    @Test
    void approvingAMasterGrantGrantsTheRoleThroughUserRoleService() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        resolvable(request);

        service().approve("req-1", NOTE, ADMIN);

        verify(userRoleService).grantRole("user-1", PlatformRole.MASTER, NOTE, ADMIN);
    }

    /** And the resolution note is the reason the role was granted: the audit row is not born empty. */
    @Test
    void theResolutionNoteIsTheReasonTheRoleWasGranted() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        resolvable(request);

        service().approve("req-1", NOTE, ADMIN);

        ArgumentCaptor<String> justification = ArgumentCaptor.forClass(String.class);
        verify(userRoleService).grantRole(eq("user-1"), eq(PlatformRole.MASTER), justification.capture(), eq(ADMIN));
        assertThat(justification.getValue()).isEqualTo(NOTE);
    }

    /**
     * Approving a {@code TableOpen} creates the draft in the requester's name, with the name they
     * proposed, and grants no role: running that one table is what they asked for.
     */
    @Test
    void approvingATableOpenCreatesTheRequestersDraftAndGrantsNoRole() {
        ApprovalRequest request = pendingTableOpen();
        resolvable(request);
        when(gameTableService.createDraftFor("user-1", TABLE_NAME)).thenReturn("table-9");

        ApprovalRequestDetailResponse response = service().approve("req-1", NOTE, ADMIN);

        assertThat(response.status()).isEqualTo("Approved");
        verify(gameTableService).createDraftFor("user-1", TABLE_NAME);
        verifyNoInteractions(userRoleService);
        // The click on the bell lands on the draft, which the request itself does not point at.
        verify(notificationService)
                .notifyApprovalResolved("user-1", NotificationType.ApprovalRequestApproved, "user", "user-1", "table-9");
    }

    /** A draft handed to an account that can no longer use it is a table nobody runs: refused, nothing done. */
    @Test
    void approvingATableOpenOfABlockedRequesterIsAConflict() {
        ApprovalRequest request = pendingTableOpen();
        request.getRequestedBy().setStatus(UserStatus.Blocked);
        resolvable(request);

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUESTER_NOT_ACTIVE);

        verifyNoInteractions(gameTableService);
        verifyNoInteractions(notificationService);
    }

    @Test
    void rejectingATableOpenCreatesNothing() {
        ApprovalRequest request = pendingTableOpen();
        resolvable(request);

        assertThat(service().reject("req-1", NOTE, ADMIN).status()).isEqualTo("Rejected");

        verifyNoInteractions(gameTableService);
        verify(notificationService)
                .notifyApprovalResolved("user-1", NotificationType.ApprovalRequestRejected, "user", "user-1", null);
    }

    @Test
    void approvingAGeneralHasNoEffectBeyondBeingResolved() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        resolvable(request);

        assertThat(service().approve("req-1", NOTE, ADMIN).status()).isEqualTo("Approved");
        verifyNoInteractions(userRoleService);
    }

    @Test
    void approvingStampsWhoResolvedItWhenAndWhy() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        User admin = resolvable(request);

        ApprovalRequestDetailResponse response = service().approve("req-1", NOTE, ADMIN);

        assertThat(response.resolvedByName()).isEqualTo(admin.getDiscordUsername());
        assertThat(response.resolutionNote()).isEqualTo(NOTE);
        assertThat(response.resolvedAt()).isNotNull();
    }

    @Test
    void rejectingStampsTheSameAndGrantsNothing() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        resolvable(request);

        ApprovalRequestDetailResponse response = service().reject("req-1", "No todavía", ADMIN);

        assertThat(response.status()).isEqualTo("Rejected");
        assertThat(response.resolutionNote()).isEqualTo("No todavía");
        verifyNoInteractions(userRoleService);
    }

    @Test
    void anAlreadyResolvedRequestIsNotResolvedAgain() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        request.resolve(ApprovalStatus.Approved, user("admin-1", "otra-admin"), "ya estaba");
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUEST_ALREADY_RESOLVED);
    }

    @Test
    void rejectingSomethingAlreadyResolvedIsRefusedToo() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        request.resolve(ApprovalStatus.Rejected, user("admin-1", "otra-admin"), "ya estaba");
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service().reject("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUEST_ALREADY_RESOLVED);
    }

    /**
     * The other half of the polymorphic-reference rule. The row outlives what it points at on purpose - "a request
     * about a deleted table is still a fact" - but resolving it anyway would be acting on a
     * ghost.
     */
    @Test
    void ifTheReferencedEntityIsGoneItDoesNotResolve() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        // Unclaimed, which is now exactly the real case: a free request gets past the claim check of the
        // tray and reaches the reference check, which is the one this test is looking at.
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));
        when(entityResolver.exists("user", "user-1")).thenReturn(false);

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUEST_ENTITY_GONE);

        assertThat(request.getStatus()).isEqualTo(ApprovalStatus.Pending);
        verifyNoInteractions(userRoleService);
    }

    @Test
    void rejectingSomethingPointingAtAGhostIsRefusedToo() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));
        when(entityResolver.exists("user", "user-1")).thenReturn(false);

        assertThatThrownBy(() -> service().reject("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUEST_ENTITY_GONE);
    }

    @Test
    void resolvingSomethingThatDoesNotExistIs404() {
        when(approvalRequestRepository.findById("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().approve("nope", NOTE, ADMIN)).isInstanceOf(NotFoundException.class);
    }

    // ------------------------------------------------- the shared tray's claim

    /**
     * Case 1 of 3: <b>a request nobody claimed is resolved</b>, and this is the test that exists so
     * nobody tightens the rule again.
     *
     * <p>It was the other way round for a while - "resolving requires it to be claimed" - and it left
     * {@code /admin/requests} unusable in the real application: that screen has Approve and Reject and
     * <b>no way to claim anything</b>, so every resolution answered 409 over a reservation it could not
     * offer. Two designs collided - requests have a screen of their own, while the claim rule
     * assumed the tray was the only place anything is resolved - and the strict rule made the tray
     * compulsory for a flow that never passed through it.
     */
    @Test
    void aRequestNobodyClaimedIsResolved() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        // Deliberately unclaimed: it is the /admin/requests path, which is the common one.
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));
        when(entityResolver.exists(request.getEntityType(), request.getEntityId())).thenReturn(true);
        when(userService.getById("admin-1")).thenReturn(user("admin-1", "damian"));

        assertThat(service().approve("req-1", NOTE, ADMIN).status()).isEqualTo("Approved");

        verify(userRoleService).grantRole("user-1", PlatformRole.MASTER, NOTE, ADMIN);
    }

    /** Case 2 of 3: the request the actor already holds, which is the path down from the tray. */
    @Test
    void aRequestTheActorAlreadyHeldIsResolved() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        User admin = resolvable(request);
        request.claim(admin, LocalDateTime.now());

        assertThat(service().approve("req-1", NOTE, ADMIN).status()).isEqualTo("Approved");
    }

    /**
     * Case 3 of 3, and the only one refused: <b>somebody else</b> holds it. A stale link, a second tab,
     * a tray that has not refreshed - the three ways of taking work off a colleague's desk, which is
     * exactly what the claim rule buys.
     *
     * <p>And it is not the rule consistency rests on: two admins resolving the same row unclaimed are
     * serialized by the pessimistic lock and the second is told "it was already resolved". This
     * one is about courtesy between colleagues, not about correctness.
     */
    @Test
    void aRequestAnotherAdminHoldsCannotBeApproved() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        request.claim(user("admin-2", "otra-admin"), LocalDateTime.now());
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.ITEM_ALREADY_CLAIMED);

        // And it left nothing half done: not the role, not the bell, not the resolved row.
        assertThat(request.getStatus()).isEqualTo(ApprovalStatus.Pending);
        verifyNoInteractions(userRoleService);
        verifyNoInteractions(notificationService);
    }

    /** Rejecting is the other half of the same act: a rule holding for only one would be an open door. */
    @Test
    void aRequestAnotherAdminHoldsCannotBeRejected() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        request.claim(user("admin-2", "otra-admin"), LocalDateTime.now());
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service().reject("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.ITEM_ALREADY_CLAIMED);

        assertThat(request.getStatus()).isEqualTo(ApprovalStatus.Pending);
    }

    /**
     * The order of the two 409s is not incidental: when both are true, «somebody already answered
     * this» is the truer sentence. Naming the colleague who claimed a request that no longer needs
     * answering would send the reader to ask them about nothing.
     */
    @Test
    void ifAlreadyResolvedItSaysSoBeforeNamingWhoHoldsIt() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        request.claim(user("admin-2", "otra-admin"), LocalDateTime.now());
        request.resolve(ApprovalStatus.Approved, user("admin-2", "otra-admin"), "ya estaba");
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode")
                .isEqualTo(ConflictException.REQUEST_ALREADY_RESOLVED);
    }

    // ------------------------------------------------------------ notification

    @Test
    void approvingNotifiesTheRequesterAndNotTheAdmins() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        resolvable(request);

        service().approve("req-1", NOTE, ADMIN);

        // To the requester, pointed at their own profile - never at /admin/requests, which they cannot open.
        verify(notificationService)
                .notifyApprovalResolved("user-1", NotificationType.ApprovalRequestApproved, "user", "user-1", null);
    }

    @Test
    void rejectingNotifiesWithTheOtherType() {
        ApprovalRequest request = pending(ApprovalRequestType.General);
        resolvable(request);

        service().reject("req-1", NOTE, ADMIN);

        verify(notificationService)
                .notifyApprovalResolved("user-1", NotificationType.ApprovalRequestRejected, "user", "user-1", null);
    }

    // ----------------------------------------------------------------- lectura

    /**
     * The screen that provokes the request asks «do I already have one of these open?», and it has to be
     * able to really ask it: reading page one of everything and inferring it is how the button comes back
     * as soon as an old pending one falls below twenty resolved ones. The filter goes through
     * {@code ?q=} and not through a parameter of its own.
     */
    @Test
    void myRequestsAcceptTheSameFilterAsTheAdminListing() {
        when(approvalRequestRepository.findAll(ArgumentMatchers.<Specification<ApprovalRequest>>any(), eq(FIRST_PAGE)))
                .thenReturn(new PageImpl<>(List.of()));

        service().listMine("user-1", "/status Pending", FIRST_PAGE);

        verify(approvalRequestRepository)
                .findAll(ArgumentMatchers.<Specification<ApprovalRequest>>any(), eq(FIRST_PAGE));
    }

    /**
     * A row carries who asked (to link their name) and the table it concerns (to link that too): the
     * pause names its table directly, the veto through its application - resolved for the whole page in
     * one call - and a request about a person names none.
     */
    @Test
    void aPageSaysWhoAskedAndWhichTableEachRequestIsAbout() {
        ApprovalRequest pause = pendingAbout(ApprovalRequestType.TablePause, "table-1");
        ApprovalRequest veto = pendingAbout(ApprovalRequestType.PlayerBan, "registration-1");
        ApprovalRequest grant = pending(ApprovalRequestType.MasterGrant);
        when(approvalRequestRepository.findAll(ArgumentMatchers.<Specification<ApprovalRequest>>any(), eq(FIRST_PAGE)))
                .thenReturn(new PageImpl<>(List.of(pause, veto, grant)));
        when(registrationService.subjectsOf(List.of("registration-1")))
                .thenReturn(Map.of("registration-1", new RegistrationSubject("registration-1", "table-2", "user-7", "bruno")));

        var rows = service().search(null, FIRST_PAGE).content();

        assertThat(rows).extracting("requestedById").containsOnly("user-1");
        assertThat(rows).extracting("gameTableId").containsExactly("table-1", "table-2", null);
        assertThat(rows).extracting("subjectName").containsExactly(null, "bruno", null);
        verify(registrationService).subjectsOf(List.of("registration-1"));
    }

    /**
     * That the requester's filter is forced and cannot be widened from the box is proven
     * against the specification itself, in {@code ApprovalSearchSpecificationTest}: that is where the
     * rule. Here it is enough that the read goes through it.
     */
    @Test
    void theDetailOfARequestThatDoesNotExistIs404() {
        when(approvalRequestRepository.findById("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().getDetail("nope"))
                .isInstanceOf(NotFoundException.class)
                .extracting("errorCode")
                .asInstanceOf(InstanceOfAssertFactories.STRING)
                .isEqualTo("NOT_FOUND");
    }

    // ------------------------------------------------------------------ armado

    /** The requester, Allowed, with no roles and no pending request unless a test says otherwise. */
    private User allowedRequester() {
        User requester = user("user-1", "carla");
        // Stubbed on the LOCKING read, not on a plain load: submit takes the requester's row with
        // PESSIMISTIC_WRITE as the first thing it does, and that is what serializes two submits by one
        // person. Stubbing getById instead would leave these tests green over a service that had
        // dropped the lock.
        when(userRepository.lockById("user-1")).thenReturn(Optional.of(requester));
        when(userRoleRepository.findActiveRoleNames("user-1")).thenReturn(Set.of("Player"));
        when(approvalRequestRepository.existsByRequestTypeAndRequestedBy_IdAndStatus(any(), anyString(), any()))
                .thenReturn(false);
        return requester;
    }

    /**
     * A request that can be resolved: it is found, its reference resolves, and the admin exists.
     *
     * <p><b>Deliberately unreserved</b>, which is the common path and the one {@code /admin/requests}
     * takes: that screen resolves without ever passing through the shared tray. The reservation only
     * matters when <em>another</em> admin holds it, and that is pinned in its own tests above.
     */
    // ------------------------------------- the two types that came along with their producer

    /**
     * Approving a {@code TablePause} applies it <b>through the {@code GameTableService}</b> and not by
     * writing the status here - the same clause that applies to the role, applied to the lifecycle. And
     * the resolution note is the pause's justification.
     */
    @Test
    void approvingATablePauseAppliesItThroughTheGameTableService() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.TablePause, "table-1");
        resolvable(request);

        service().approve("req-1", NOTE, ADMIN);

        verify(gameTableService).applyApprovedPause("table-1", "admin-1", "user-1", NOTE);
    }

    /**
     * <b>And rejecting it has an effect, which is what did not exist before.</b> {@code reject} had no
     * {@code switch} because a rejection used to do nothing; asking for the pause already moved the
     * table, so saying no has to put it back in {@code InProgress} or it is stranded.
     */
    @Test
    void rejectingATablePausePutsTheTableBack() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.TablePause, "table-1");
        resolvable(request);

        service().reject("req-1", NOTE, ADMIN);

        verify(gameTableService).revertRequestedPause("table-1", "admin-1", NOTE);
    }

    /** Approving a finish or a cancellation closes the table through the {@code GameTableService}. */
    @Test
    void approvingAFinishOrACancellationClosesTheTableThroughTheGameTableService() {
        ApprovalRequest finish = pendingAbout(ApprovalRequestType.TableFinish, "table-1");
        resolvable(finish);
        service().approve("req-1", NOTE, ADMIN);
        verify(gameTableService).applyApprovedFinish("table-1", "admin-1", "user-1", NOTE);

        ApprovalRequest cancel = pendingAbout(ApprovalRequestType.TableCancel, "table-2");
        resolvable(cancel);
        service().approve("req-1", NOTE, ADMIN);
        verify(gameTableService).applyApprovedCancel("table-2", "admin-1", "user-1", NOTE);
    }

    /** Rejecting either one sends the table back to where it was, which only the {@code GameTableService} knows. */
    @Test
    void rejectingAFinishOrACancellationPutsTheTableBack() {
        ApprovalRequest finish = pendingAbout(ApprovalRequestType.TableFinish, "table-1");
        resolvable(finish);
        service().reject("req-1", NOTE, ADMIN);
        verify(gameTableService).revertRequestedFinish("table-1", "admin-1", NOTE);

        ApprovalRequest cancel = pendingAbout(ApprovalRequestType.TableCancel, "table-2");
        resolvable(cancel);
        service().reject("req-1", NOTE, ADMIN);
        verify(gameTableService).revertRequestedCancel("table-2", "admin-1", NOTE);
    }

    /**
     * An admin cancelling over a waiting request closes it as rejected, with the cancellation's reason and the
     * admin as resolver, and tells its requester - but never sends the table back, because it ends Canceled.
     */
    @Test
    void anAdminCancellingATableRejectsItsPendingRequestWithoutPuttingTheTableBack() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.TablePause, "table-1");
        resolvable(request);
        when(approvalRequestRepository.findIdsByEntityAndTypes(eq("table-1"), any(), eq(ApprovalStatus.Pending)))
                .thenReturn(List.of("req-1"));
        ChangeTableStatusRequest cancellation = new ChangeTableStatusRequest(NOTE);

        service().cancelTable("table-1", ADMIN, cancellation);

        assertThat(request.getStatus()).isEqualTo(ApprovalStatus.Rejected);
        assertThat(request.getResolutionNote()).isEqualTo(NOTE);
        InOrder order = inOrder(approvalRequestRepository, gameTableService, notificationService);
        order.verify(approvalRequestRepository).lockById("req-1");
        order.verify(gameTableService).cancel("table-1", "admin-1", cancellation);
        verify(notificationService).notifyApprovalResolved(
                "user-1", NotificationType.ApprovalRequestRejected, "game_table", "table-1", null);
        verify(gameTableService, never()).revertRequestedPause(anyString(), anyString(), anyString());
        verify(gameTableService, never()).revertRequestedFinish(anyString(), anyString(), anyString());
        verify(gameTableService, never()).revertRequestedCancel(anyString(), anyString(), anyString());
    }

    /** A table nobody was asking about is cancelled as before: no request is touched and nobody is told twice. */
    @Test
    void anAdminCancellingATableWithNothingPendingJustCancelsIt() {
        ChangeTableStatusRequest cancellation = new ChangeTableStatusRequest(NOTE);

        service().cancelTable("table-1", ADMIN, cancellation);

        verify(gameTableService).cancel("table-1", "admin-1", cancellation);
        verify(approvalRequestRepository, never()).lockById(anyString());
        verifyNoInteractions(notificationService);
    }

    /** A master who is not an admin cannot cancel those statuses, so nothing of the request is read or written. */
    @Test
    void aNonAdminCancellingGoesStraightToTheTable() {
        CurrentUser master = new CurrentUser("master-1", Set.of("Master"));
        ChangeTableStatusRequest cancellation = new ChangeTableStatusRequest(NOTE);

        service().cancelTable("table-1", master, cancellation);

        verify(gameTableService).cancel("table-1", "master-1", cancellation);
        verifyNoInteractions(approvalRequestRepository);
    }

    /** Asking moves the table first, which is also the lock, and writes the request about that table. */
    @Test
    void askingToFinishOrCancelMovesTheTableAndOpensARequestAboutIt() {
        allowedRequester();
        when(entityResolver.exists(ApprovalEntityResolver.GAME_TABLE, "table-1")).thenReturn(true);
        when(approvalRequestRepository.save(any(ApprovalRequest.class))).thenAnswer(call -> call.getArgument(0));

        service().submitTableFinish("table-1", WHY, REQUESTER);
        service().submitTableCancel("table-1", WHY, REQUESTER);

        InOrder order = inOrder(gameTableService, approvalRequestRepository);
        order.verify(gameTableService).markFinishRequested("table-1", "user-1");
        order.verify(approvalRequestRepository).save(any(ApprovalRequest.class));
        order.verify(gameTableService).markCancelRequested("table-1", "user-1");
        order.verify(approvalRequestRepository).save(any(ApprovalRequest.class));
    }

    /** The generic endpoint cannot open the two new types either. */
    @Test
    void theGenericEndpointDoesNotOpenFinishOrCancelRequests() {
        allowedRequester();

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.TableFinish, WHY, null, REQUESTER))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service().submit(ApprovalRequestType.TableCancel, WHY, null, REQUESTER))
                .isInstanceOf(InvalidRequestException.class);
    }

    /** The older types still have no effect when rejected: that is what a rejection normally is. */
    @Test
    void rejectingTheOlderTypesStillHasNoEffect() {
        ApprovalRequest request = pending(ApprovalRequestType.MasterGrant);
        resolvable(request);

        service().reject("req-1", NOTE, ADMIN);

        verifyNoInteractions(userRoleService);
        verifyNoInteractions(gameTableService);
    }

    /**
     * <b>A veto is decided by an admin.</b> Approving the request is the veto, written through
     * {@code RegistrationService} - the one place that writes {@code Blocked} - with the admin's note as
     * its reason.
     */
    @Test
    void anAdminApprovingAVetoRequestVetoesThroughTheRegistrationService() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.PlayerBan, "reg-1");
        resolvable(request);
        when(registrationService.tableIdOf("reg-1")).thenReturn("table-1");

        service().approve("req-1", NOTE, ADMIN);

        verify(registrationService).applyApprovedBlock("reg-1", "admin-1", NOTE);
    }

    /** The veto points at an application, so the outcome carries the table for the requester's click to land on. */
    @Test
    void theVetoOutcomeTravelsWithTheTableOfTheApplication() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.PlayerBan, "reg-1");
        resolvable(request);
        when(registrationService.tableIdOf("reg-1")).thenReturn("table-1");

        service().reject("req-1", NOTE, ADMIN);

        verify(notificationService)
                .notifyApprovalResolved("user-1", NotificationType.ApprovalRequestRejected, request.getEntityType(), "reg-1", "table-1");
    }

    /** Rejecting a veto request moves nothing: nothing had moved when it was asked for. */
    @Test
    void rejectingAVetoRequestDoesNotMoveTheApplication() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.PlayerBan, "reg-1");
        resolvable(request);
        when(registrationService.tableIdOf("reg-1")).thenReturn("table-1");

        service().reject("req-1", NOTE, ADMIN);

        verify(registrationService, never()).applyApprovedBlock(anyString(), anyString(), anyString());
    }

    /**
     * A veto request whose application is gone - withdrawn, or taken with its deleted table - can still be
     * refused, which is the only way it leaves the tray; approving it is acting on a ghost and stays a 409.
     */
    @Test
    void aVetoRequestWhoseApplicationIsGoneCanBeRefusedButNotApproved() {
        ApprovalRequest refused = pendingAbout(ApprovalRequestType.PlayerBan, "reg-1");
        resolvable(refused);
        when(entityResolver.exists(refused.getEntityType(), "reg-1")).thenReturn(false);
        when(registrationService.tableIdOf("reg-1")).thenReturn("table-1");

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.REQUEST_ENTITY_GONE);

        ApprovalRequestDetailResponse answer = service().reject("req-1", NOTE, ADMIN);

        assertThat(answer.status()).isEqualTo(ApprovalStatus.Rejected.name());
        verify(registrationService, never()).applyApprovedBlock(anyString(), anyString(), anyString());
    }

    /** An admin who asked for a veto as a master of the table does not decide it: another admin does. */
    @Test
    void nobodyApprovesAVetoTheyAskedForThemselves() {
        ApprovalRequest own = persisted(new ApprovalRequest(
                ApprovalRequestType.PlayerBan, ApprovalRequestType.PlayerBan.entityType(), "reg-1",
                user("admin-1", "damian"), WHY));
        resolvable(own);
        when(registrationService.tableIdOf("reg-1")).thenReturn("table-1");

        assertThatThrownBy(() -> service().approve("req-1", NOTE, ADMIN))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("errorCode", ConflictException.OWN_REQUEST_NOT_APPROVABLE);
        assertThat(own.getStatus()).isEqualTo(ApprovalStatus.Pending);
        verify(registrationService, never()).applyApprovedBlock(anyString(), anyString(), anyString());
    }

    /** Refusing one's own veto request stays open: it is how the person who asked takes it back. */
    @Test
    void anAdminCanRefuseAVetoTheyAskedForThemselves() {
        ApprovalRequest own = persisted(new ApprovalRequest(
                ApprovalRequestType.PlayerBan, ApprovalRequestType.PlayerBan.entityType(), "reg-1",
                user("admin-1", "damian"), WHY));
        resolvable(own);
        when(registrationService.tableIdOf("reg-1")).thenReturn("table-1");

        ApprovalRequestDetailResponse answer = service().reject("req-1", NOTE, ADMIN);

        assertThat(answer.status()).isEqualTo(ApprovalStatus.Rejected.name());
    }

    /**
     * Asking for a veto takes the table's lock before anything else, and does not lock the requester:
     * two masters asking about one person serialize on the table, and locking the user after it would
     * invert the order a pause request takes the same two rows in.
     */
    @Test
    void askingForAVetoLocksTheTableFirstAndNeverTheRequester() {
        when(masterService.isMasterOf("table-1", "master-1")).thenReturn(true);
        when(userService.getById("master-1")).thenReturn(user("master-1", "ana"));
        when(entityResolver.exists("table_registration", "reg-1")).thenReturn(true);
        when(approvalRequestRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        service().submitPlayerBan("table-1", "reg-1", WHY, new CurrentUser("master-1", Set.of("Master")));

        InOrder order = inOrder(registrationService, masterService);
        order.verify(registrationService).lockTable("table-1");
        order.verify(masterService).isMasterOf("table-1", "master-1");
        order.verify(registrationService).requireBlockableOn("table-1", "reg-1");
        verify(userRepository, never()).lockById(anyString());
    }

    /** An application the veto cannot apply to is refused when asked, and no request is opened. */
    @Test
    void aVetoOnSomebodyWhoIsNotAPlayerOpensNoRequest() {
        when(masterService.isMasterOf("table-1", "master-1")).thenReturn(true);
        doThrow(new ConflictException("A registration in status Candidate cannot be blocked"))
                .when(registrationService).requireBlockableOn("table-1", "reg-1");

        assertThatThrownBy(() ->
                        service().submitPlayerBan("table-1", "reg-1", WHY, new CurrentUser("master-1", Set.of("Master"))))
                .isInstanceOf(ConflictException.class);

        verify(approvalRequestRepository, never()).save(any());
    }

    /** Only somebody running the table asks for a veto on it, whatever platform role they hold. */
    @Test
    void somebodyWhoDoesNotRunTheTableCannotAskForAVeto() {
        when(masterService.isMasterOf("table-1", "admin-1")).thenReturn(false);

        assertThatThrownBy(() -> service().submitPlayerBan("table-1", "reg-1", WHY, ADMIN))
                .isInstanceOf(ForbiddenActionException.class);
        verify(approvalRequestRepository, never()).save(any());
    }

    /**
     * {@code POST /api/v1/requests} only ever opens a request about the person asking, and still takes
     * no {@code entityId}. The two types whose entity is something else have doors of their
     * own on the aggregate they are about; reaching for them here invents no entity.
     *
     * <p><b>400 and not 403</b>, by the rule the project keeps repeating: 403 is who you are, 400 is
     * what you sent. Anybody at all may open a request here - what cannot be opened here is a request
     * <em>of this type</em>, and no change of actor would make it work. The type travels in the body.
     */
    @Test
    void theGenericEndpointDoesNotOpenTheTypesThatAreAboutSomethingElse() {
        allowedRequester();

        assertThatThrownBy(() -> service().submit(ApprovalRequestType.TablePause, WHY, null, REQUESTER))
                .isInstanceOf(InvalidRequestException.class);
        verify(approvalRequestRepository, never()).save(any());
    }

    /**
     * <b>The veto request listing names who is to be vetoed.</b> It is the hole the contract had:
     * {@code ApprovalRequestSummaryResponse} says who asked and why, which is right for the shared tray
     * - there the entity <em>is</em> the requester - and leaves a {@code Primary} with two open requests
     * on their table telling them apart by the wording of the reason alone. A decision about a person is
     * taken by their name.
     */
    @Test
    void theVetoRequestListingNamesWhoIsToBeVetoed() {
        ApprovalRequest request = pendingAbout(ApprovalRequestType.PlayerBan, "reg-1");
        when(masterService.canOversee("table-1", "primary-1")).thenReturn(true);
        when(registrationService.subjectsOfTable("table-1"))
                .thenReturn(Map.of("reg-1", new RegistrationSubject("reg-1", "table-1", "player-9", "morgana")));
        when(approvalRequestRepository.findByRequestTypeAndStatusAndEntityIdInOrderByCreatedAtAsc(
                        eq(ApprovalRequestType.PlayerBan), eq(ApprovalStatus.Pending), any()))
                .thenReturn(List.of(request));

        List<BanRequestResponse> pending = service().listBanRequests("table-1", "primary-1");

        assertThat(pending).hasSize(1);
        assertThat(pending.getFirst().requestId()).isEqualTo("req-1");
        assertThat(pending.getFirst().registrationId()).isEqualTo("reg-1");
        assertThat(pending.getFirst().targetUserId()).isEqualTo("player-9");
        assertThat(pending.getFirst().targetUserName()).isEqualTo("morgana");
        assertThat(pending.getFirst().requestedByName()).isEqualTo("carla");
        assertThat(pending.getFirst().justification()).isEqualTo(WHY);
    }

    /** Somebody who does not run the table does not read its veto requests. */
    @Test
    void anOutsiderCannotReadATablesVetoRequests() {
        when(masterService.isMasterOf("table-1", "stranger")).thenReturn(false);

        assertThatThrownBy(() -> service().listBanRequests("table-1", "stranger"))
                .isInstanceOf(ForbiddenActionException.class);
    }


    private User resolvable(ApprovalRequest request) {
        User admin = user("admin-1", "damian");
        when(approvalRequestRepository.lockById("req-1")).thenReturn(Optional.of(request));
        when(entityResolver.exists(request.getEntityType(), request.getEntityId())).thenReturn(true);
        when(userService.getById("admin-1")).thenReturn(admin);
        return admin;
    }

    /** A pending request about something other than the requester - the two later types. */
    private static ApprovalRequest pendingAbout(ApprovalRequestType type, String entityId) {
        return persisted(new ApprovalRequest(type, type.entityType(), entityId, user("user-1", "carla"), WHY));
    }

    private static ApprovalRequest pendingTableOpen() {
        return persisted(new ApprovalRequest(
                ApprovalRequestType.TableOpen, "user", "user-1", user("user-1", "carla"), WHY, TABLE_NAME));
    }

    private static ApprovalRequest pending(ApprovalRequestType type) {
        ApprovalRequest request =
                new ApprovalRequest(type, type.entityType(), "user-1", user("user-1", "carla"), WHY);
        return persisted(request);
    }

    /** JPA stamps the id and createdAt on persist; a unit test has no JPA, so it does it here. */
    private static ApprovalRequest persisted(ApprovalRequest request) {
        ReflectionTestUtils.setField(request, "id", "req-1");
        ReflectionTestUtils.setField(request, "createdAt", java.time.LocalDateTime.now());
        return request;
    }

    private static User user(String id, String discordUsername) {
        User user = new User("discord-" + id, discordUsername);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
