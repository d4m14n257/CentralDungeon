package com.centraldungeon.features.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * Later profile edit: display name and ISO 3166-1 alpha-2 country are required, the time zone is
 * optional and left as it is when absent.
 *
 * @param name     the display name
 * @param country  where they play from, ISO 3166-1 alpha-2
 * @param timeZone the IANA zone id their times are shown in, or null to keep the current one. Whether
 *                 it is a real zone is checked by the service, which answers {@code INVALID_TIME_ZONE}
 */
public record UpdateUserRequest(
        @NotBlank @Size(max = 64) String name,
        @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String country,
        @Size(max = 64) @Nullable String timeZone) {
}
