package com.centraldungeon.features.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The first-time onboarding step: display name, ISO 3166-1 alpha-2 country and IANA time zone id,
 * all required. Whether the time zone is a real one is checked by the service, which answers
 * {@code INVALID_TIME_ZONE}.
 *
 * @param name     the display name they want across the site
 * @param country  where they play from, ISO 3166-1 alpha-2
 * @param timeZone the IANA zone id their times are shown in, such as {@code America/Mexico_City}
 */
public record CompleteOnboardingRequest(
        @NotBlank @Size(max = 64) String name,
        @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String country,
        @NotBlank @Size(max = 64) String timeZone) {
}
