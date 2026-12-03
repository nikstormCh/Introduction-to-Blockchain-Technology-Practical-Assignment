BEGIN;
CREATE TABLE IF NOT EXISTS proof_of_prompt.blockchain_references (
    accepted_request_id uuid PRIMARY KEY REFERENCES proof_of_prompt.accepted_requests,
    chain_id numeric(78,0) NOT NULL CHECK (chain_id > 0),
    registry_address text NOT NULL CHECK (registry_address ~ '^0x[0-9a-f]{40}$'),
    transaction_hash text NOT NULL CHECK (transaction_hash ~ '^0x[0-9a-f]{64}$'),
    UNIQUE (chain_id, transaction_hash)
);
GRANT SELECT, INSERT ON proof_of_prompt.blockchain_references TO :"app_role";
COMMIT;
