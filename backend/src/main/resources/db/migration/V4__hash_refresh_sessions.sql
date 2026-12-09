-- PostgreSQL's built-in SHA-256 preserves existing refresh credentials for one exchange.
ALTER TABLE refresh_tokens RENAME COLUMN token TO token_hash;
ALTER TABLE refresh_tokens ADD COLUMN logout_key_hash varchar(64);
UPDATE refresh_tokens
SET token_hash = encode(sha256(convert_to(token_hash, 'UTF8')), 'hex'),
    logout_key_hash = encode(sha256(convert_to(token_hash, 'UTF8')), 'hex');
ALTER TABLE refresh_tokens ALTER COLUMN token_hash TYPE varchar(64);
ALTER TABLE refresh_tokens ALTER COLUMN logout_key_hash SET NOT NULL;
ALTER TABLE refresh_tokens ADD UNIQUE (logout_key_hash);
-- The unique constraint on token_hash already indexes credential lookup.
DROP INDEX idx_refresh_tokens_token;
