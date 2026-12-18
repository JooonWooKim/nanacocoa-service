ALTER TABLE members ADD COLUMN profile_verification_failures INT NOT NULL DEFAULT 0;
ALTER TABLE members ADD COLUMN profile_verification_until_ms BIGINT NULL;
