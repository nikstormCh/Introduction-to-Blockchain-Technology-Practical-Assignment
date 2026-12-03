package ee.ut.proofofprompt.proof_of_prompt.blockchain;

/** Submission outcome is separate from blockchain confirmation. */
public record BlockchainSubmissionOutcome(Status submissionStatus, BlockchainReference reference,
                                          String explanation, boolean outcomeSaved) {
    public enum Status { NOT_STARTED, SUBMITTING, SUBMITTED, FAILED, UNKNOWN }

    public BlockchainSubmissionOutcome withSaved(boolean saved) {
        return new BlockchainSubmissionOutcome(submissionStatus, reference, explanation, saved);
    }
}
