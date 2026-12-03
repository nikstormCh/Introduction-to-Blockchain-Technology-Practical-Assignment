BEGIN;
CREATE TABLE IF NOT EXISTS proof_of_prompt.blockchain_submissions (
    accepted_request_id uuid PRIMARY KEY REFERENCES proof_of_prompt.accepted_requests,
    submission_status text NOT NULL DEFAULT 'NOT_STARTED'
        CHECK (submission_status IN ('NOT_STARTED', 'SUBMITTING', 'SUBMITTED', 'FAILED', 'UNKNOWN')),
    explanation text NOT NULL DEFAULT 'No submission attempt recorded'
);
INSERT INTO proof_of_prompt.blockchain_submissions (accepted_request_id, submission_status, explanation)
SELECT accepted_request_id, 'SUBMITTED', 'Transaction reference retained; confirmation must be checked separately'
FROM proof_of_prompt.blockchain_references
ON CONFLICT DO NOTHING;
GRANT SELECT, INSERT ON proof_of_prompt.blockchain_submissions TO :"app_role";
GRANT UPDATE (submission_status, explanation) ON proof_of_prompt.blockchain_submissions TO :"app_role";
COMMIT;
