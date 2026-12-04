-- Refresh token rotation (specs/004-complete-registration/research.md R5, data-model.md).
-- chain_id groups the tokens of one sign-in on one device; replaced_at marks a token that
-- rotation replaced. Only adds columns: the previous backend doesn't know them, and its inserts
-- get a chain from the default.
ALTER TABLE refresh_tokens
    ADD COLUMN chain_id UUID NOT NULL DEFAULT gen_random_uuid(),
    ADD COLUMN replaced_at TIMESTAMPTZ;

-- Sign-out and the theft alarm revoke a whole chain.
CREATE INDEX refresh_tokens_chain_id_idx ON refresh_tokens (chain_id);
