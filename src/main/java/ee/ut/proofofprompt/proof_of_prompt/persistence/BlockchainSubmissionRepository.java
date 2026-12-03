package ee.ut.proofofprompt.proof_of_prompt.persistence;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainSubmissionOutcome;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Repository
public class BlockchainSubmissionRepository {
    private final JdbcTemplate database;
    private final BlockchainReferenceRepository references;

    public BlockchainSubmissionRepository(JdbcTemplate database, BlockchainReferenceRepository references) {
        this.database = database;
        this.references = references;
    }

    @Transactional
    public boolean beginSubmission(UUID requestId) {
        database.update("""
                INSERT INTO proof_of_prompt.blockchain_submissions (accepted_request_id)
                VALUES (?) ON CONFLICT DO NOTHING
                """, requestId);
        return database.update("""
                UPDATE proof_of_prompt.blockchain_submissions
                SET submission_status = 'SUBMITTING', explanation = 'Submission started; confirmation has not been checked'
                WHERE accepted_request_id = ? AND submission_status IN ('NOT_STARTED', 'FAILED')
                """, requestId) == 1;
    }

    public BlockchainSubmissionOutcome findOutcome(UUID requestId) {
        var reference = references.findReference(requestId).orElse(null);
        if (reference != null) {
            return new BlockchainSubmissionOutcome(BlockchainSubmissionOutcome.Status.SUBMITTED, reference,
                    "Transaction reference retained; confirmation must be checked separately", true);
        }
        return database.query("""
                SELECT submission_status, explanation FROM proof_of_prompt.blockchain_submissions WHERE accepted_request_id = ?
                """, (row, number) -> new BlockchainSubmissionOutcome(
                BlockchainSubmissionOutcome.Status.valueOf(row.getString(1)), null, row.getString(2), true), requestId)
                .stream().findFirst().orElse(new BlockchainSubmissionOutcome(BlockchainSubmissionOutcome.Status.NOT_STARTED,
                        null, "No submission attempt recorded", true));
    }

    @Transactional
    public void recordOutcome(UUID requestId, BlockchainSubmissionOutcome outcome) {
        if (outcome.reference() != null) {
            var existing = references.findReference(requestId);
            if (existing.isEmpty()) references.saveReference(requestId, outcome.reference());
            else if (!existing.get().equals(outcome.reference())) throw new IllegalStateException("Conflicting transaction reference");
        }
        database.update("""
                UPDATE proof_of_prompt.blockchain_submissions SET submission_status = ?, explanation = ?
                WHERE accepted_request_id = ?
                """, outcome.submissionStatus().name(), outcome.explanation(), requestId);
    }
}
