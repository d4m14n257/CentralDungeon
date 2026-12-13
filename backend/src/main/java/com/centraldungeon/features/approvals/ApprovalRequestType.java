package com.centraldungeon.features.approvals;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * What somebody is asking for. One mechanism, several requests.
 *
 * <p><b>Seven now, and each of the last four arrived with its producer.</b> The first three were declared
 * on their own because {@code TablePause} and {@code PlayerBan} had nobody to emit them: declaring
 * them early would have created two enum values nothing emits, the same orphan that
 * {@code PauseRequested} used to be. Both constants landed here together with the flows that
 * produce them. That is also the polymorphic reference paying off: the column is a
 * {@code VARCHAR(32)}, so adding a flow was adding a constant and never an {@code ALTER TABLE}.
 *
 * <p><b>The two new ones point somewhere other than the requester</b>, which the first three never
 * did. That is what {@link ApprovalEntityResolver}'s switch was left throwing for: a type whose
 * {@code entity_type} has no case there answers a misleading 404 on every submit and logs a WARN
 * for ever in the orphan sweep.
 *
 * <p><b>Every type carries the kind of entity its request is about</b> ({@link #entityType()}). The
 * reference is polymorphic and has no foreign key, so the pair
 * {@code entity_type}/{@code entity_id} is resolved by the service and by
 * {@link ApprovalOrphanCheckService}, never by a {@code @ManyToOne}. The first three types below all answer
 * {@code "user"}: {@code TableOpen} asks for a table that does not exist yet and {@code General} is
 * about no entity at all, and both columns are {@code NOT NULL} - so they point at the person who
 * asked, which is true and keeps the invariant that both columns are always set without a
 * nullable column per flow. The last two point at a {@code game_table} and at a
 * {@code table_registration}.
 */
public enum ApprovalRequestType {

    /**
     * "Make me a master." Approving it grants {@code PlatformRole.MASTER} through
     * {@code UserRoleService}, the one place a role is ever written.
     */
    MasterGrant(ApprovalEntityResolver.USER),

    /**
     * "Open a table, there is nothing to play." Approving it records that the request stands; it does
     * <b>not</b> create the table. The admin creates it {@code Unassigned} and assigns a master,
     * which is the same circuit seen from its other end. Creating it automatically is not a
     * choice that was refused - it is impossible: the request carries no name, no system, no seats and
     * no agenda.
     */
    TableOpen(ApprovalEntityResolver.USER),

    /** Anything else somebody wants to tell the team. Approving or rejecting it has no effect beyond being resolved. */
    General(ApprovalEntityResolver.USER),

    /**
     * "Pause my table." The master asks, an admin answers.
     *
     * <p>The first type whose entity is not the requester: it points at the {@code game_table},
     * because the request is about the table and a co-master reading the tray has to see which one.
     * Submitting it moves the table to {@code PauseRequested} in the same transaction - which is how
     * a state that used to be an orphan finally gets a producer.
     *
     * <p>Approving moves it to {@code Pause} with the resolution note as the justification
     * {@code table_status_changes} requires. <b>Rejecting has an effect too</b>, which no type
     * before this one had: the table goes back to {@code InProgress}. A table left sitting in
     * {@code PauseRequested} after being told no would be a table stuck in a waiting room.
     *
     * <p>It goes to the admins, so it <b>is</b> in {@code /admin/queue}.
     */
    TablePause(ApprovalEntityResolver.GAME_TABLE),

    /**
     * "Veto this person from our table." Any master of the table asks, with a reason, and <b>an admin
     * decides</b>, from the shared tray or from the request listing like every other type. Nothing
     * about the person changes while it waits.
     *
     * <p>It points at the {@code table_registration} being vetoed. Approving applies the veto through
     * {@code RegistrationService}, the one place that writes {@code Blocked}.
     */
    PlayerBan(ApprovalEntityResolver.TABLE_REGISTRATION),

    /**
     * "Close my table, it ran its course." The Primary master asks, an admin answers.
     *
     * <p>Points at the {@code game_table}, like {@link #TablePause}. Submitting it moves an
     * {@code InProgress} table to {@code FinishRequested} in the same transaction. Approving moves it
     * to {@code Finished}; rejecting sends it back to {@code InProgress}.
     */
    TableFinish(ApprovalEntityResolver.GAME_TABLE),

    /**
     * "Cancel my table." The Primary master asks, an admin answers, for a table that is already public
     * ({@code Opened}, {@code InProgress} or {@code Pause}).
     *
     * <p>Submitting it moves the table to {@code CancelRequested}. Approving moves it to
     * {@code Canceled}; rejecting sends it back to the status it came from, which is read from the
     * table's status history because it can be any of the three.
     */
    TableCancel(ApprovalEntityResolver.GAME_TABLE);

    /** What kind of thing this request is about, as {@code approval_requests.entity_type} spells it. */
    private final String entityType;

    ApprovalRequestType(String entityType) {
        this.entityType = entityType;
    }

    /**
     * Returns the name this type travels under.
     *
     * <p><b>{@code @JsonValue} is here on purpose, and it is not decoration.</b> The constants are
     * already spelled the way the wire spells them, so Jackson's default would happen to produce the
     * same string today - and would stop the day a constant is renamed or a type is added with a
     * different wire name. {@code PlatformRole} learned that the expensive way: it crossed HTTP
     * without this and every request naming a role answered 400 while every response published the
     * value it rejected. One method defines the spelling for reading and for writing at once,
     * so the two cannot drift, and {@code ApprovalRequestTypeJsonTest} pins both directions.
     *
     * @return the wire name, never null
     */
    @JsonValue
    public String wireName() {
        return name();
    }

    /**
     * What kind of entity a request of this type is about.
     *
     * <p>The service asks this <em>before</em> inserting and again before resolving, and the orphan
     * sweep asks it of every unresolved row. Keeping the answer on the type is what lets a new
     * flow pointing at a {@code game_table} without touching either of them.
     *
     * @return the entity type, as {@code approval_requests.entity_type} spells it
     */
    public String entityType() {
        return entityType;
    }

    /**
     * Looks a type up by the name the API publishes.
     *
     * <p>The second door, the same shape {@code PlatformRole.fromRoleName} has and for the same
     * reason: a type name reaches the backend as JSON in a request body, resolved by
     * {@link #wireName()}'s {@code @JsonValue}, and as literal text inside {@code ?q=} when somebody
     * types {@code /request_type MasterGrant}. This one is the forgiving door - a search box has to
     * survive being typed into, so it matches case-insensitively and an unknown name is simply
     * nobody rather than a 400.
     *
     * @param wireName a type name, in any case
     * @return the matching constant, or empty when it is not one of the seven
     */
    public static Optional<ApprovalRequestType> fromWireName(String wireName) {
        String normalized = wireName.toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(type -> type.name().toLowerCase(Locale.ROOT).equals(normalized))
                .findFirst();
    }
}
