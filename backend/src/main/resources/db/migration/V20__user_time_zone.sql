-- The time zone each person chose, as an IANA id such as America/Mexico_City. Timestamps stay in
-- UTC everywhere; this only says how to show them to that person. Nullable because people who
-- already completed onboarding have not picked one yet.
ALTER TABLE users
    ADD COLUMN time_zone VARCHAR(64) NULL AFTER country;
