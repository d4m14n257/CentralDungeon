package com.centraldungeon.features.tables;

import com.centraldungeon.features.approvals.ApprovalService;
import com.centraldungeon.common.model.PageResponse;
import com.centraldungeon.common.security.CurrentUser;
import com.centraldungeon.features.tables.dto.AddMasterRequest;
import com.centraldungeon.features.tables.dto.AdminTableSummaryResponse;
import com.centraldungeon.features.tables.dto.AssignMastersRequest;
import com.centraldungeon.features.tables.dto.ChangeTableStatusRequest;
import com.centraldungeon.features.tables.dto.CreateGameTableRequest;
import com.centraldungeon.features.tables.dto.GameTableDetailResponse;
import com.centraldungeon.features.tables.dto.GameTableHistoryResponse;
import com.centraldungeon.features.tables.dto.GameTableSummaryResponse;
import com.centraldungeon.features.tables.dto.MasterSummaryResponse;
import com.centraldungeon.features.tables.dto.SetSeekingPlayersRequest;
import com.centraldungeon.features.tables.dto.TableStatusChangeResponse;
import com.centraldungeon.features.tables.dto.UpdateGameTableRequest;
import com.centraldungeon.features.users.dto.UserSummaryResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Covers the game table aggregate: the table itself, its masters and its status history. */
@RestController
@RequestMapping("/api/v1/game-tables")
public class GameTableController {

    /** The service that owns the table's lifecycle - a controller never reaches a repository. */
    private final GameTableService gameTableService;

    /**
     * The one mechanism every request that needs an approval goes through.
     *
     * <p>A second collaborator, and the only endpoint that uses it is {@link #requestPause}. It is
     * here rather than folded into {@code GameTableService} because asking for a pause writes two
     * things - the table's status and an {@code approval_requests} row - and the row has one owner.
     * The alternative would be {@code GameTableService} creating approval requests, which is the
     * second mechanism, and approvals are meant to have exactly one.
     */
    private final ApprovalService approvalService;

    /**
     * @param gameTableService the service that owns the table's lifecycle and its rules
     * @param approvalService  the one mechanism behind a requested pause
     */
    public GameTableController(GameTableService gameTableService, ApprovalService approvalService) {
        this.gameTableService = gameTableService;
        this.approvalService = approvalService;
    }

    /**
     * The public explorer. Newest first by default, which closes an old gap: with no sort the rows came back
     * in physical order - oldest first, since the ids are time-ordered UUIDv7 - so a table published today
     * could fall off the first page as the table grew. The default lives here and not in the JPQL so an
     * explicit ?sort= still wins.
     *
     * @param q           the search box, in the explorer's search language: a bare term searches the table's
     *                    name, and {@code /table_system}, {@code /table_tag} and
     *                    {@code /table_platform} resolve through their synonym groups.
     *                    Null or blank means no criteria
     * @param pageable    page, size and sort; newest first, with a tie-break by id
     * @param currentUser the actor, from the token. It goes into the WHERE so a master never sees
     *                    their own table in the list meant for applying
     * @return 200 with one page of tables the actor could apply to
     */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<GameTableSummaryResponse> list(
            @RequestParam(required = false) @Nullable String q,
            @PageableDefault(sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.list(q, pageable, currentUser.userId());
    }

    /**
     * /admin/tables - the management listing, unfiltered by membership.
     *
     * <p><b>Every table by default</b>, not only the ones waiting on a review: reviewing
     * moved to the shared tray of {@code /admin/queue}, and what this screen is for is
     * finding a table and acting on it. {@code Deleted} is never listed, whatever is asked for.
     *
     * @param q        the search box, in the explorer's search language. On top of the explorer's four commands
     *                 it takes {@code /table_status} over the closed list of states and
     *                 {@code /table_master} over the masters' names. Null or blank means no criteria
     * @param status   which statuses to list, or null for all of them but {@code Deleted}. It stays
     *                 alongside {@code ?q=} because it is how the frontend keeps the state in the URL
     *                 for the filter that is a control and not a typed command
     * @param pageable page, size and sort, with a tie-break by id
     * @return 200 with one page of tables for the admin listing
     */
    @GetMapping("/admin")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public PageResponse<AdminTableSummaryResponse> listForAdmin(
            @RequestParam(required = false) @Nullable String q,
            @RequestParam(required = false) @Nullable List<GameTableStatus> status,
            @PageableDefault(sort = {"createdAt", "id"}) Pageable pageable) {
        return gameTableService.listForAdmin(q, status, pageable);
    }

    /**
     * The public detail of a table, /tables/:id.
     *
     * @param id          the table to read
     * @param currentUser the actor, from the token. The schedule clash flag is computed for them and
     *                    for nobody else
     * @return 200 with the table. 404 when it does not exist or the actor is vetoed from it - a 403
     *         there would confirm what the 404 denies
     */
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse getDetail(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.getDetail(id, currentUser.userId());
    }

    /**
     * /master/tables/:id and /admin/tables/:id - membership, or the admin rank, checked in the
     * service before any data is read.
     *
     * @param id          the table to read
     * @param currentUser the actor, from the token
     * @return 200 with the table as its master sees it. 403 when the actor neither runs it nor is an admin
     */
    @GetMapping("/{id}/managed")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse getManagedDetail(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.getManagedDetail(id, currentUser.userId());
    }

    /**
     * The table's lifecycle history, oldest first - who moved it, where to, and why.
     *
     * @param id          the table
     * @param currentUser the actor, from the token; the service checks they may see it
     * @return 200 with the whole history. Not paginated: it is bounded by the eleven states and read
     *         as a single timeline
     */
    @GetMapping("/{id}/status-history")
    @PreAuthorize("isAuthenticated()")
    public List<TableStatusChangeResponse> getStatusHistory(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.getStatusHistory(id, currentUser.userId());
    }

    /**
     * /my/tables - only the tables where the actor holds an active Player registration.
     *
     * @param pageable    page, size and sort; newest first
     * @param currentUser the actor, from the token
     * @return 200 with one page of the tables they play at
     */
    @GetMapping("/mine")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<GameTableSummaryResponse> listMine(
            @PageableDefault(sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.listMine(currentUser.userId(), pageable);
    }

    /**
     * /my/tables/history - the tables the actor played at that are now over, with when each one
     * closed and their own final attendance. A table still live, {@code Pause} included
     * stays on {@link #listMine} instead - the two never overlap on any one table.
     *
     * <p>Not the same read as {@link #listMine} with a different filter: the card here has no seat count
     * and no schedule-clash warning, and carries {@code closed_at} and the attendance aggregate
     * that a live card has no use for. See {@link GameTableHistoryResponse}.
     *
     * @param pageable    page, size and sort; newest first
     * @param currentUser the actor, from the token
     * @return 200 with one page of the tables they played at that have ended
     */
    @GetMapping("/mine/history")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<GameTableHistoryResponse> listMineHistory(
            @PageableDefault(sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.listMineHistory(currentUser.userId(), pageable);
    }

    /**
     * /master/tables - every table where the actor is a master of any type, any status. Membership,
     * not the platform role: somebody made a co-master without holding {@code Master}
     * still sees their table here.
     *
     * @param pageable    page, size and sort; newest first
     * @param currentUser the actor, from the token
     * @return 200 with one page of the tables they run
     */
    @GetMapping("/managed")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<GameTableSummaryResponse> listManaged(
            @PageableDefault(sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.listManaged(currentUser.userId(), pageable);
    }

    /**
     * Creating a table needs the platform role Master - "I can create tables", nothing about a
     * specific one. The creator becomes the table's Primary.
     *
     * @param request     the draft
     * @param currentUser the actor, from the token; they become the Primary
     * @return 201 with the created table in Preparation, and its Location header
     */
    @PostMapping
    @PreAuthorize("hasRole('MASTER')")
    public ResponseEntity<GameTableDetailResponse> create(
            @Valid @RequestBody CreateGameTableRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        GameTableDetailResponse created = gameTableService.create(request, currentUser.userId());
        return ResponseEntity.created(URI.create("/api/v1/game-tables/" + created.id())).body(created);
    }

    /**
     * The master editing their own table - the wizard's second pass, and how a table sent back with
     * {@code ChangesRequested} is corrected.
     *
     * <p>{@code isAuthenticated()} and no role, like every other endpoint about a concrete table:
     * membership decides, and only the service can see it.
     *
     * @param id          the table to edit
     * @param request     the whole table as it should end up. It is a replacement and not a patch:
     *                    an absent field empties it
     * @param currentUser the actor, from the token
     * @return 200 with the table after the edit. 403 when the actor does not run it, 409 when it is
     *         past the point where its master may rewrite it or when the new agenda clashes,
     *         400 when the agenda overlaps itself
     */
    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse update(
            @PathVariable String id, @Valid @RequestBody UpdateGameTableRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.update(id, request, currentUser.userId());
    }

    /**
     * An admin rewriting somebody else's table - its own path rather than {@link #update} with
     * a second rule inside, because one path answering two ways depending on who asks is the shape the project
     * removed on purpose.
     *
     * <p>Every master of the table is told, and a closed table cannot be rewritten. The rules are in
     * {@code GameTableService.adminUpdate}.
     *
     * @param id          the table to edit
     * @param request     the whole table as it should end up - a replacement and not a patch
     * @param currentUser the admin, from the token
     * @return 200 with the table after the edit. 403 when the actor is not an admin, 409 when the
     *         table is closed, reserved by another admin, smaller than its roster
     *         ({@code CAPACITY_BELOW_PLAYERS}) or its agenda clashes with its Primary's other tables,
     *         400 when the agenda overlaps itself
     */
    @PutMapping("/{id}/admin-edit")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse adminUpdate(
            @PathVariable String id, @Valid @RequestBody UpdateGameTableRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.adminUpdate(id, request, currentUser.userId());
    }

    /**
     * A table an admin creates without running it. It is born Unassigned, with no Primary, and
     * only {@link #assignMasters} moves it on.
     *
     * @param request     the draft
     * @param currentUser the admin, from the token. Recorded as the author, not as a master
     * @return 201 with the created table in Unassigned, and its Location header
     */
    @PostMapping("/unassigned")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public ResponseEntity<GameTableDetailResponse> createUnassigned(
            @Valid @RequestBody CreateGameTableRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        GameTableDetailResponse created = gameTableService.createUnassigned(request, currentUser.userId());
        return ResponseEntity.created(URI.create("/api/v1/game-tables/" + created.id())).body(created);
    }

    /**
     * Hands an Unassigned table its first masters, which opens it directly - review is skipped,
     * because an admin already vouched for it by creating it.
     *
     * @param id          the table
     * @param request     who runs it and who co-runs it
     * @param currentUser the admin, from the token; recorded in the status history
     * @return 200 with the table, now Opened. 409 if it was not Unassigned
     */
    @PostMapping("/{id}/assign-masters")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse assignMasters(
            @PathVariable String id, @Valid @RequestBody AssignMastersRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.assignInitialMasters(id, request, currentUser.userId());
    }

    /**
     * An admin approving a master's draft - the only way Preparation reaches Opened.
     *
     * @param id          the table to approve
     * @param currentUser the admin, from the token; recorded in the status history
     * @return 200 with the table, now Opened. 409 if it was not awaiting review
     */
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse approve(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.approve(id, currentUser.userId());
    }

    /**
     * Sends a draft back to its master with a reason. The reason is required, and it is what the
     * master reads on the status tab.
     *
     * @param id          the table
     * @param request     the justification
     * @param currentUser the admin, from the token
     * @return 200 with the table, now ChangesRequested
     */
    @PostMapping("/{id}/request-changes")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse requestChanges(
            @PathVariable String id, @Valid @RequestBody ChangeTableStatusRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.requestChanges(id, currentUser.userId(), request);
    }

    /**
     * The master sending their draft to review for the first time.
     *
     * <p>{@code isAuthenticated()} and no role: membership, not role, decides who may act on THIS
     * table, and the service checks it before touching anything.
     *
     * @param id          the table
     * @param currentUser the actor, from the token
     * @return 200 with the table, now in Preparation. 403 when the actor does not run it, 409 when it
     *         was not a draft
     */
    @PostMapping("/{id}/submit")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse submitForReview(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.submitForReview(id, currentUser.userId());
    }

    /**
     * The master sending a corrected draft back for review.
     *
     * <p>{@code isAuthenticated()} and no role: membership, not role, decides who may act on THIS
     * table, and the service checks it before touching anything.
     *
     * @param id          the table
     * @param currentUser the actor, from the token
     * @return 200 with the table, back in Preparation. 403 when the actor does not run it
     */
    @PostMapping("/{id}/resubmit")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse resubmit(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.resubmit(id, currentUser.userId());
    }

    /**
     * The master declaring play has begun: Opened to InProgress.
     *
     * @param id          the table
     * @param currentUser the actor, from the token; the service checks membership
     * @return 200 with the table, now InProgress
     */
    @PostMapping("/{id}/start")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse start(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.start(id, currentUser.userId());
    }

    /**
     * An admin closing a table that ran its course. The Primary master asks for it with
     * {@link #requestFinish}.
     *
     * @param id          the table
     * @param currentUser the admin, from the token
     * @return 200 with the table, now Finished
     */
    @PostMapping("/{id}/finish")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse finish(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.finish(id, currentUser.userId());
    }

    /**
     * Ending a table early, with a reason on the record. The one transition with more than one valid
     * origin.
     *
     * <p>Either the Primary or an admin may call it, and which of the two the actor is gets resolved
     * inside the service rather than here - a {@code @PreAuthorize} cannot see membership. An admin
     * cancels from any cancelable status; the Primary only a table that was never public, and gets
     * 409 {@code CANCEL_NEEDS_REVIEW} from {@code Opened}, {@code InProgress} or {@code Pause}, where
     * {@link #requestCancel} is the way. An admin cancelling a table that was waiting on a pause, finish or
     * cancel request also closes that request as rejected, in the same transaction.
     *
     * @param id          the table
     * @param request     the justification, required
     * @param currentUser the actor, from the token
     * @return 200 with the table, now Canceled
     */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse cancel(
            @PathVariable String id, @Valid @RequestBody ChangeTableStatusRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return approvalService.cancelTable(id, currentUser, request);
    }

    /**
     * The master <em>asking</em> for a pause. InProgress to PauseRequested, plus the request
     * an admin will answer - one transaction, in {@code ApprovalService}.
     *
     * <p><b>Why the route is here and not {@code POST /api/v1/requests}.</b> That endpoint takes no
     * {@code entityId} on purpose, so nobody can file a request in somebody else's name,
     * and here the entity is not the person asking. Putting the table in the path is what lets the
     * authorization - running <em>this</em> table - be checked at all; the service does
     * the checking, because no {@code @PreAuthorize} can see a row in {@code masters}.
     *
     * <p>{@code isAuthenticated()} and no role, like every other endpoint about a concrete table.
     *
     * @param id          the table
     * @param request     the justification, required - it is what the admin reads in the tray
     * @param currentUser the actor, from the token
     * @return 200 with the table, now PauseRequested. 403 when the actor does not run it, 409
     *         {@code PAUSE_ALREADY_REQUESTED} when it is already waiting on one
     */
    @PostMapping("/{id}/request-pause")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse requestPause(
            @PathVariable String id,
            @Valid @RequestBody ChangeTableStatusRequest request,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return approvalService.submitTablePause(id, request.justification(), currentUser);
    }

    /**
     * The Primary master <em>asking</em> to finish the table. InProgress to FinishRequested, plus the
     * request an admin will answer - one transaction, in {@code ApprovalService}.
     *
     * @param id          the table
     * @param request     the justification, required - it is what the admin reads in the tray
     * @param currentUser the actor, from the token
     * @return 200 with the table, now FinishRequested. 403 when the actor sees the table but is not its
     *         Primary, 409 when it is not InProgress
     */
    @PostMapping("/{id}/request-finish")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse requestFinish(
            @PathVariable String id,
            @Valid @RequestBody ChangeTableStatusRequest request,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return approvalService.submitTableFinish(id, request.justification(), currentUser);
    }

    /**
     * The Primary master <em>asking</em> to cancel a public table. Opened, InProgress or Pause to
     * CancelRequested, plus the request an admin will answer.
     *
     * @param id          the table
     * @param request     the justification, required - it is what the admin reads in the tray
     * @param currentUser the actor, from the token
     * @return 200 with the table, now CancelRequested. 403 when the actor sees the table but is not its
     *         Primary, 409 when it is not Opened, InProgress or Pause
     */
    @PostMapping("/{id}/request-cancel")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse requestCancel(
            @PathVariable String id,
            @Valid @RequestBody ChangeTableStatusRequest request,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return approvalService.submitTableCancel(id, request.justification(), currentUser);
    }

    /**
     * An admin pausing a table directly. A master <em>asking</em> for a pause is
     * {@link #requestPause}, which is the other road into {@code Pause}.
     *
     * @param id          the table
     * @param request     the justification, required
     * @param currentUser the admin, from the token
     * @return 200 with the table, now Pause. Its agenda freezes there
     */
    @PostMapping("/{id}/pause")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse pause(
            @PathVariable String id, @Valid @RequestBody ChangeTableStatusRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.pauseDirect(id, currentUser.userId(), request);
    }

    /**
     * Bringing a paused table back. The service re-checks the schedule clash it may now have and re-lays
     * the pending sessions from the resume date.
     *
     * @param id          the table
     * @param currentUser the admin, from the token
     * @return 200 with the table, back in play
     */
    @PostMapping("/{id}/resume")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public GameTableDetailResponse resume(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.resume(id, currentUser.userId());
    }

    /**
     * Turning the search for players on or off on a running table. Whether the actor runs the table is
     * decided in the service, from the token.
     *
     * @param id          the table
     * @param request     whether to look for players
     * @param currentUser the actor, from the token
     * @return 200 with the table. 403 when the actor does not run it; 409 when it is not in progress, or
     *         {@code TABLE_FULL} when it has no free seat to look for
     */
    @PutMapping("/{id}/seeking-players")
    @PreAuthorize("isAuthenticated()")
    public GameTableDetailResponse setSeekingPlayers(
            @PathVariable String id, @Valid @RequestBody SetSeekingPlayersRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.setSeekingPlayers(id, request, currentUser.userId());
    }

    /**
     * Only a table that was never public. Membership and state are checked in
     * the service; 204 because there is nothing left to return.
     *
     * @param id          the table to delete
     * @param currentUser the actor, from the token
     * @return nothing - 204. 409 once anybody has seen or applied to the table, which is cancelled
     *         instead of deleted
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id, @AuthenticationPrincipal CurrentUser currentUser) {
        gameTableService.delete(id, currentUser.userId());
    }

    /**
     * Adds a co-master, or promotes one to Primary. Keeping exactly one live Primary is the
     * service's job.
     *
     * @param id          the table
     * @param request     who to add or promote, and as what
     * @param currentUser the actor, from the token; the service checks membership
     * @return 200 with the table's masters after the change
     */
    @PostMapping("/{id}/masters")
    @PreAuthorize("isAuthenticated()")
    public List<MasterSummaryResponse> addOrPromoteMaster(
            @PathVariable String id, @Valid @RequestBody AddMasterRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.addOrPromoteMaster(id, currentUser.userId(), request);
    }

    /**
     * Removes a co-master. The row is marked, not dropped: who ran a table is a record.
     *
     * <p>200 and not 204, unlike the table's own delete: the caller needs the list it has to
     * re-render, and asking for it in a second request would show a stale section in between.
     *
     * @param id          the table
     * @param userId      who to remove
     * @param currentUser the actor, from the token; the service checks membership
     * @return 200 with the table's masters after the change. 403 when the actor is not its Primary,
     *         409 when the target is the Primary - handing the role over comes first
     */
    @DeleteMapping("/{id}/masters/{userId}")
    @PreAuthorize("isAuthenticated()")
    public List<MasterSummaryResponse> removeMaster(
            @PathVariable String id, @PathVariable String userId, @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.removeMaster(id, currentUser.userId(), userId);
    }

    /**
     * The people search behind adding a co-master, scoped to one table.
     *
     * <p>It is not {@code GET /api/v1/users/search}: that one is an admin directory and its own
     * Javadoc said widening it would have to be a decision rather than a side effect. This
     * is that decision, taken the other way - instead of opening the directory to more roles, the
     * search hangs off the table and the service checks the actor is <b>this</b> table's Primary
     * before answering. It also covers the case a role check cannot: a Primary an admin assigned
     * without giving them the {@code Master} role would fail {@code hasRole('MASTER')}
     * while legitimately running the table.
     *
     * @param id          the table the search is for
     * @param query       the search box. Shorter than two characters, or empty, it finds nobody
     * @param pageable    size only, as the order is the server's; ten at a time, which is a picker's worth, never more than
     *                    twenty and never beyond the first page
     * @param currentUser the actor, from the token
     * @return 200 with up to twenty people who could be made a master of this table. 403 when the
     *         actor is not its Primary
     */
    @GetMapping("/{id}/master-candidates")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<UserSummaryResponse> searchMasterCandidates(
            @PathVariable String id,
            @RequestParam(name = "q", required = false) @Nullable String query,
            @PageableDefault(size = 10) Pageable pageable,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return gameTableService.searchMasterCandidates(id, currentUser.userId(), query, pageable);
    }
}
