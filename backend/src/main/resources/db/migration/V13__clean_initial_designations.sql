-- V13__clean_initial_designations.sql
-- Remove legacy V2 hardcoded designation defaults ONLY if not referenced by any existing user account.
-- Any designation actively assigned to existing faculty or administrator accounts is preserved.
DELETE FROM designation
WHERE title IN (
    'Dean / Director',
    'Head of Department (HOD)',
    'Associate Professor',
    'Assistant Professor',
    'Professor',
    'Lab Instructor / Technical Assistant',
    'Faculty Club Advisor',
    'Research Scholar / Fellow'
)
AND NOT EXISTS (
    SELECT 1
    FROM app_user
    WHERE app_user.designation IS NOT NULL
      AND LOWER(TRIM(app_user.designation)) = LOWER(TRIM(designation.title))
);
