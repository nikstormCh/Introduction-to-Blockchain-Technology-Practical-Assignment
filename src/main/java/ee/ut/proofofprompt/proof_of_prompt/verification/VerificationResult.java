package ee.ut.proofofprompt.proof_of_prompt.verification;

import java.time.Instant;

public record VerificationResult(Status status, Instant checkedAtUtc, String explanation) {
    public enum Status { VALID, INVALID, PENDING, ERROR }

    public static VerificationResult checked(Status status, String explanation) {
        return new VerificationResult(status, Instant.now(), explanation);
    }
}
