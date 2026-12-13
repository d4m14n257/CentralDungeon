package com.centraldungeon.features.approvals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.centraldungeon.features.approvals.dto.SubmitApprovalRequestRequest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * How {@link ApprovalRequestType} crosses HTTP, in both directions.
 *
 * <p>This test exists because enum serialization has already bitten this project once. {@code PlatformRole} crossed
 * HTTP without {@code @JsonValue}: every response published {@code "Player"} - built by hand in a
 * mapper - and every request carrying that same value was rejected with a 400. No service test could
 * see it, because a service test calls the method with the enum already in hand, and the frontend's
 * tests mock the fetch. The only thing that catches it is asking the mapper, which is what this does.
 *
 * <p>The constants here already coincide with their wire names, so Jackson's default would happen to
 * produce the same strings today. That is precisely why the pin is worth having: it is the day
 * somebody renames a constant, or adds a type whose wire name differs, that the two would drift - and
 * the drift is silent in exactly one direction.
 *
 * <p>Jackson 3 ({@code tools.jackson.*}), like the rest of the application.
 */
class ApprovalRequestTypeJsonTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void itSerializesWithTheWireNameAndNotTheConstant() {
        assertThat(json.writeValueAsString(ApprovalRequestType.MasterGrant)).isEqualTo("\"MasterGrant\"");
        assertThat(json.writeValueAsString(ApprovalRequestType.TableOpen)).isEqualTo("\"TableOpen\"");
        assertThat(json.writeValueAsString(ApprovalRequestType.General)).isEqualTo("\"General\"");
    }

    /** What the API publishes is what the API accepts - otherwise the frontend cannot hand back what it read. */
    @Test
    void itDeserializesTheSameValueTheResponsePublishes() {
        for (ApprovalRequestType type : ApprovalRequestType.values()) {
            String published = json.writeValueAsString(type).replace("\"", "");

            assertThat(json.readValue("\"" + published + "\"", ApprovalRequestType.class)).isEqualTo(type);
        }
    }

    @Test
    void aRequestBodyBindsWithTheTypeTheFrontendSends() {
        SubmitApprovalRequestRequest request = json.readValue(
                "{\"type\":\"MasterGrant\",\"justification\":\"quiero dirigir\"}",
                SubmitApprovalRequestRequest.class);

        assertThat(request.type()).isEqualTo(ApprovalRequestType.MasterGrant);
        assertThat(request.justification()).isEqualTo("quiero dirigir");
    }

    /**
     * All seven, <b>and each with its producer</b>. A type declared without the flow that emits it is an
     * orphan, so adding one means adding its producer in the same change and updating this list.
     */
    @Test
    void theSevenTypesExistEachWithItsProducer() {
        assertThat(ApprovalRequestType.values())
                .containsExactly(
                        ApprovalRequestType.MasterGrant, ApprovalRequestType.TableOpen, ApprovalRequestType.General,
                        ApprovalRequestType.TablePause, ApprovalRequestType.PlayerBan,
                        ApprovalRequestType.TableFinish, ApprovalRequestType.TableCancel);

        assertThat(json.readValue("\"TablePause\"", ApprovalRequestType.class))
                .isEqualTo(ApprovalRequestType.TablePause);
        assertThat(json.readValue("\"PlayerBan\"", ApprovalRequestType.class))
                .isEqualTo(ApprovalRequestType.PlayerBan);
        assertThat(json.readValue("\"TableFinish\"", ApprovalRequestType.class))
                .isEqualTo(ApprovalRequestType.TableFinish);
        assertThat(json.readValue("\"TableCancel\"", ApprovalRequestType.class))
                .isEqualTo(ApprovalRequestType.TableCancel);
    }

    /**
     * The two doors, side by side: the JSON body and the text of a {@code ?q=} when somebody types
     * {@code /request_type MasterGrant}. They differ on purpose in how much they forgive - a body is
     * exact, a search box survives being typed into - and the second fails more quietly: it does not
     * da 400, matchea cero filas.
     */
    @Test
    void theBodyIsExactAndTheSearchBoxForgives() {
        assertThatThrownBy(() -> json.readValue("\"mastergrant\"", ApprovalRequestType.class))
                .isInstanceOf(Exception.class);

        assertThat(ApprovalRequestType.fromWireName("mastergrant")).contains(ApprovalRequestType.MasterGrant);
        assertThat(ApprovalRequestType.fromWireName("MASTERGRANT")).contains(ApprovalRequestType.MasterGrant);
        assertThat(ApprovalRequestType.fromWireName("Wizard")).isEmpty();
    }

    /**
     * Every type declares which kind of entity it is about. The first three are about the person
     * asking, which keeps the entity reference non-null without a nullable column per flow; the
     * table and registration types are the first that point at something else, and therefore the first that need a
     * case in {@link ApprovalEntityResolver}.
     */
    @Test
    void everyTypeDeclaresItsEntityType() {
        assertThat(ApprovalRequestType.MasterGrant.entityType()).isEqualTo(ApprovalEntityResolver.USER);
        assertThat(ApprovalRequestType.TableOpen.entityType()).isEqualTo(ApprovalEntityResolver.USER);
        assertThat(ApprovalRequestType.General.entityType()).isEqualTo(ApprovalEntityResolver.USER);
        assertThat(ApprovalRequestType.TablePause.entityType()).isEqualTo(ApprovalEntityResolver.GAME_TABLE);
        assertThat(ApprovalRequestType.PlayerBan.entityType()).isEqualTo(ApprovalEntityResolver.TABLE_REGISTRATION);
        assertThat(ApprovalRequestType.TableFinish.entityType()).isEqualTo(ApprovalEntityResolver.GAME_TABLE);
        assertThat(ApprovalRequestType.TableCancel.entityType()).isEqualTo(ApprovalEntityResolver.GAME_TABLE);
    }
}
