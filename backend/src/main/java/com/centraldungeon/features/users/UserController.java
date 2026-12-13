package com.centraldungeon.features.users;

import com.centraldungeon.common.model.PageResponse;
import com.centraldungeon.common.security.CurrentUser;
import com.centraldungeon.features.users.dto.CompleteOnboardingRequest;
import com.centraldungeon.features.users.dto.UpdateUserRequest;
import com.centraldungeon.features.users.dto.UserDetailResponse;
import com.centraldungeon.features.users.dto.UserSummaryResponse;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * People. Deliberately small: reading the caller's own profile, the picker that admins use to assign
 * masters, the onboarding step and the later profile edit.
 *
 * <p>There is no "get user by id" here. Public profiles and their visibility window
 * belong to the profile feature, and a user directory is not opened wider than the screens that need it.
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    /** The only collaborator: a controller never reaches a repository. */
    private final UserService userService;

    /**
     * @param userService the service that owns people, roles and the auth snapshot
     */
    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * The caller's own profile. The whole frontend shell is built from this: the contexts the
     * switcher offers, whether onboarding still blocks, the avatar and the karma.
     *
     * @param currentUser the actor, from the token. There is no id parameter, so this can only ever
     *                    answer about the caller
     * @return 200 with their profile
     */
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public UserDetailResponse me(@AuthenticationPrincipal CurrentUser currentUser) {
        return userService.getDetailResponse(currentUser.userId());
    }

    /**
     * User picker of /admin/tables (assigning masters). Admin-only for now: the only screen that
     * needs it is an admin one, and a user directory is not something to open wider than the
     * current consumer needs. When a Primary master gets to add a Secondary from /master/tables/:id,
     * widening this is an explicit decision, not a side effect.
     *
     * <p>The query syntax lives in SearchQueryParser; the fields it accepts, in UserSearchField.
     *
     * @param query    the search box. Shorter than two characters, or empty, it finds nobody: the
     *                 picker is not a way to list the directory
     * @param pageable size only, as the order is the server's; ten at a time, which is a picker's worth, never more than twenty
     *                 and never beyond the first page
     * @return 200 with up to twenty people who can be picked
     */
    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('ADMIN','OWNER')")
    public PageResponse<UserSummaryResponse> search(
            @RequestParam(name = "q", required = false) @Nullable String query,
            @PageableDefault(size = 10) Pageable pageable) {
        return userService.search(query, pageable);
    }

    /**
     * Completes onboarding, the blocking first-time step: name, country and time zone.
     *
     * @param request     the name, country and time zone they chose
     * @param currentUser the actor, from the token. This endpoint can only edit the caller's own
     *                    profile - there is no id to point somewhere else
     * @return 200 with their profile, now past onboarding. 409 {@code ONBOARDING_ALREADY_COMPLETED}
     *         if they were already past it: this door does not work as an edit. 400
     *         {@code INVALID_TIME_ZONE} if the time zone is not an IANA zone id
     */
    @PostMapping("/me/onboarding")
    @PreAuthorize("isAuthenticated()")
    public UserDetailResponse completeOnboarding(
            @Valid @RequestBody CompleteOnboardingRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return userService.completeOnboarding(currentUser.userId(), request);
    }

    /**
     * Edits the caller's name, country and, optionally, time zone once onboarding is done.
     *
     * @param request     the new name and country, and the new time zone if it changes
     * @param currentUser the actor, from the token
     * @return 200 with their profile. 409 {@code ONBOARDING_PENDING} if they have not completed
     *         onboarding yet: that step has its own endpoint. 400 {@code INVALID_TIME_ZONE} if the
     *         time zone is not an IANA zone id
     */
    @PatchMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public UserDetailResponse updateProfile(
            @Valid @RequestBody UpdateUserRequest request, @AuthenticationPrincipal CurrentUser currentUser) {
        return userService.updateProfile(currentUser.userId(), request);
    }
}
