-- LOCAL DEMONSTRATION ONLY. Never apply to a shared/public/production database.
-- The corresponding demo password is LocalDemo-<username>!
-- Passwords are public demo credentials, not real secrets.
-- Run explicitly AFTER Flyway has created users and authorities.
-- Existing passwords and enabled flags are preserved.
-- The original, unchanged approver1 demo account also receives ROLE_REQUESTER.
-- A different account with the same username is not granted the extra role.
BEGIN;

WITH demo_users(username, password_hash, authority) AS (
    VALUES
        ('requester1', '$2b$10$d5T/NsQjyqLvJApdS1CY6.GK4sqyLFt.9xaNnzfvr7kJKkRdgYrhm', 'ROLE_REQUESTER'),
        ('requester2', '$2b$10$YGLXhWPMrTr20AD5.Ub9Mu9mDVfaRtt9PEqXy2w5axZuf2jtkpkCS', 'ROLE_REQUESTER'),
        ('approver1', '$2b$10$VeIl50AFB14CFu3AzybR7ukbrtglFtpUlpMRHCKPbll/lQ37NK7k6', 'ROLE_APPROVER'),
        ('approver2', '$2b$10$VdONNHwRUpX5NuUSjr933ebY.HdBxBWdW5G7od4UkhHzPQp.geSDm', 'ROLE_APPROVER'),
        ('approver3', '$2b$10$I4n7cBOqhRCSmdsZhhBqNOHHXkCHnQfLsMPlxR.ynK08CESA.pKTi', 'ROLE_APPROVER'),
        ('approver4', '$2b$10$w7IEAU4/dHUQdqFCX8FukOKfWpvyd.WbI/IvohDnWrNgtf2P6zMjW', 'ROLE_APPROVER'),
        ('approver5', '$2b$10$PPBmJn/7t/0YUiQ7CRltC.lQR8cDcgoGIl4m3pD//MwSGXH2xOGqW', 'ROLE_APPROVER'),
        ('approver6', '$2b$10$VR7YhSResjTayAMWSuDtf.lTqY0j0b2V43876tsdXChHIsmFV6sSi', 'ROLE_APPROVER'),
        ('approver7', '$2b$10$CkRscfxPB6P4yAF2KmGcWu/S6kH0s//a664JCegYuzmOLmQj0a/nK', 'ROLE_APPROVER'),
        ('approver8', '$2b$10$3Fr.6.vRDbu1LKlrwn6VuuI7dYZP8pyK3.1EwswMmpcjdhczO6H9i', 'ROLE_APPROVER'),
        ('approver9', '$2b$10$tcd1L./MlT3BvGLygwyySOobrV1oEO0qCtWmKb1LdSrTuYihsmuWW', 'ROLE_APPROVER'),
        ('approver10', '$2b$10$1POdCOlK/C9zHrhxEtW7D.IIkxcHtYBpuFVlHeiC24Qt6J4YErqvq', 'ROLE_APPROVER')
), inserted_users AS (
    INSERT INTO users (username, password, enabled)
    SELECT username, password_hash, TRUE FROM demo_users
    ON CONFLICT (username) DO NOTHING
    RETURNING username
)
INSERT INTO authorities (username, authority)
SELECT i.username, d.authority
FROM inserted_users i
JOIN demo_users d ON d.username = i.username;

-- This separate statement also upgrades an existing approver1 from the
-- previous version of the demo seed. Match its original BCrypt hash and
-- existing approver role, so unrelated or password-rotated accounts are untouched.
INSERT INTO authorities (username, authority)
SELECT u.username, 'ROLE_REQUESTER'
FROM users u
JOIN authorities a ON a.username = u.username AND a.authority = 'ROLE_APPROVER'
WHERE u.username = 'approver1'
  AND u.password = '$2b$10$VeIl50AFB14CFu3AzybR7ukbrtglFtpUlpMRHCKPbll/lQ37NK7k6'
ON CONFLICT (username, authority) DO NOTHING;

COMMIT;
