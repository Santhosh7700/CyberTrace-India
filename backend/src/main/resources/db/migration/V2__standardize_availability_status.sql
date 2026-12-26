-- Standardize investigator availability_status to AVAILABLE, BUSY, ON_LEAVE
UPDATE investigator_profiles
SET availability_status = 'BUSY'
WHERE availability_status IN ('ACTIVE_DUTY', 'HIGH_WORKLOAD');

ALTER TABLE investigator_profiles
    DROP CONSTRAINT IF EXISTS investigator_profiles_availability_status_check;

ALTER TABLE investigator_profiles
    ADD CONSTRAINT investigator_profiles_availability_status_check
    CHECK (availability_status IN ('AVAILABLE', 'BUSY', 'ON_LEAVE'));
