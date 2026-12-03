package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import ee.ut.proofofprompt.proof_of_prompt.crypto.SignedReceiptHasher;
import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidenceRepository;
import ee.ut.proofofprompt.proof_of_prompt.persistence.BlockchainReferenceRepository;
import ee.ut.proofofprompt.proof_of_prompt.persistence.BlockchainSubmissionRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import java.io.IOException;
import java.util.UUID;

import static ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainSubmissionOutcome.Status.*;

@Service
public class ReceiptRegistrationService {
    private final AcceptedRequestEvidenceRepository evidence;
    private final BlockchainReferenceRepository references;
    private final BlockchainSubmissionRepository submissions;

    public ReceiptRegistrationService(AcceptedRequestEvidenceRepository evidence, BlockchainReferenceRepository references,
                                      BlockchainSubmissionRepository submissions) {
        this.evidence = evidence;
        this.references = references;
        this.submissions = submissions;
    }

    public record Registration(String receiptHash, BlockchainReference reference, boolean submitted) {}

    public Registration registerReceipt(UUID requestId, ReceiptRegistryClient registry) throws IOException {
        boolean previouslyKnown = references.findReference(requestId).isPresent();
        var result = submitReceipt(requestId, registry);
        if (result.submissionStatus() != SUBMITTED || result.reference() == null) throw new IOException(result.explanation());
        if (!result.outcomeSaved()) throw new IOException("Transaction returned but its reference could not be retained: " + result.reference().transactionHash());
        var receipt = evidence.findSignedReceipt(requestId).orElseThrow();
        return new Registration(SignedReceiptHasher.computeSignedReceiptHash(receipt), result.reference(), !previouslyKnown);
    }

    public BlockchainSubmissionOutcome submitReceipt(UUID requestId, ReceiptRegistryClient registry) {
        BlockchainReference reference = null;
        boolean started = false;
        try {
            var receipt = evidence.findSignedReceipt(requestId)
                    .orElseThrow(() -> new IllegalArgumentException("No accepted request with ID " + requestId));
            String hash = SignedReceiptHasher.computeSignedReceiptHash(receipt);
            var previous = references.findReference(requestId);
            if (previous.isPresent()) {
                reference = previous.get();
                if (!reference.equals(registry.reference(reference.transactionHash())))
                    return new BlockchainSubmissionOutcome(FAILED, reference, "Saved transaction belongs to a different chain or registry", true);
                registry.checkDeployment();
                return new BlockchainSubmissionOutcome(SUBMITTED, reference, "Using retained transaction reference; check confirmation separately", true);
            }
            if (!submissions.beginSubmission(requestId)) {
                var recorded = submissions.findOutcome(requestId);
                // Recover a mined submission whose response or database write was lost.
                try {
                    registry.checkDeployment();
                    reference = registry.reference(registry.findRegistrationTransaction(hash));
                    return retain(requestId, new BlockchainSubmissionOutcome(SUBMITTED, reference,
                            "Recovered existing registration; check confirmation separately", false));
                } catch (IOException notEstablished) {
                    return new BlockchainSubmissionOutcome(recorded.submissionStatus(), recorded.reference(),
                            recorded.explanation() + ". Previous transaction could not be established; no new transaction sent", true);
                }
            }
            started = true;
            var submitted = registry.submitReceipt(hash);
            String transactionHash = submitted.isPresent() ? submitted.get() : registry.findRegistrationTransaction(hash);
            reference = registry.reference(transactionHash);
            return retain(requestId, new BlockchainSubmissionOutcome(SUBMITTED, reference,
                    "Transaction reference obtained; check confirmation separately", false));
        } catch (ReceiptSubmissionUncertainException uncertain) {
            return retain(requestId, new BlockchainSubmissionOutcome(UNKNOWN, null, uncertain.getMessage(), false));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return started ? retain(requestId, new BlockchainSubmissionOutcome(UNKNOWN, reference, "Submission interrupted; reconcile before retrying", false))
                    : new BlockchainSubmissionOutcome(UNKNOWN, reference, "Submission interrupted", false);
        } catch (IOException failure) {
            var outcome = new BlockchainSubmissionOutcome(FAILED, reference, failure.getMessage(), false);
            return started ? retain(requestId, outcome) : outcome;
        } catch (DataAccessException | TransactionException storageFailure) {
            return new BlockchainSubmissionOutcome(UNKNOWN, reference,
                    "Could not confirm submission storage. Inspect existing references before retrying", false);
        }
    }

    private BlockchainSubmissionOutcome retain(UUID requestId, BlockchainSubmissionOutcome outcome) {
        try {
            submissions.recordOutcome(requestId, outcome);
            return outcome.withSaved(true);
        } catch (DataAccessException | TransactionException failure) {
            return outcome.withSaved(false);
        }
    }
}
