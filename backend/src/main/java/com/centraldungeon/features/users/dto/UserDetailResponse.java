package com.centraldungeon.features.users.dto;

import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The signed-in person's own view of themselves - what {@code GET /users/me} answers and what the
 * whole frontend shell is built from.
 *
 * <p>Richer than the summary because this one only ever describes the caller to themselves. Nothing
 * here is exposed about somebody else.
 *
 * @param id                the person's identifier
 * @param name              their display name, or null while onboarding is incomplete
 * @param country           where they play from, ISO 3166-1 alpha-2, or null while incomplete
 * @param timeZone          the IANA zone id they chose to see times in, or null if they have not
 *                          chosen one yet. Private: no response about somebody else carries it
 * @param needsOnboarding   whether the app has to send them to the onboarding screen before
 *                          anything else. Derived from name and country, so the frontend
 *                          never has to re-derive the rule
 * @param roles             the global roles they hold right now. Used to decide which
 *                          contexts the switcher offers - <b>never to authorize anything</b>, which
 *                          the backend does endpoint by endpoint
 * @param hasManagedTables  whether they run at least one table. Membership, not role: it is what
 *                          makes the Master context worth offering even to someone without the
 *                          Master role, and the reason the two are kept apart
 */
public record UserDetailResponse(
        String id,
        @Nullable String name,
        @Nullable String country,
        @Nullable String timeZone,
        boolean needsOnboarding,
        Set<String> roles,
        boolean hasManagedTables) {
}
