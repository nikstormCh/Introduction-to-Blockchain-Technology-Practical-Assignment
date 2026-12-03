package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import ee.ut.proofofprompt.proof_of_prompt.persistence.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainSubmissionOutcome.Status.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReceiptRegistrationServiceTest {
    private final AcceptedRequestEvidenceRepository evidence = mock();
    private final BlockchainReferenceRepository references = mock();
    private final BlockchainSubmissionRepository submissions = mock();
    private final ReceiptRegistryClient registry = mock();
    private final ReceiptRegistrationService service = new ReceiptRegistrationService(evidence, references, submissions);
    private final CommittedRequest request = new CommitmentService().commit(List.of(new InputMessage(MessageRole.USER, "Test")));

    ReceiptRegistrationServiceTest() throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var receipt = new RequestAcceptanceReceiptIssuer(keys.getPrivate(), "test", Clock.systemUTC()).issueSignedReceipt(request, "model");
        when(evidence.findSignedReceipt(request.acceptedRequestId())).thenReturn(Optional.of(receipt));
        when(submissions.beginSubmission(request.acceptedRequestId())).thenReturn(true);
    }

    @Test
    void ambiguousSendIsRetainedAsUnknown() throws Exception {
        when(registry.submitReceipt(anyString())).thenThrow(new ReceiptSubmissionUncertainException(new java.io.IOException("Timeout")));
        var result = service.submitReceipt(request.acceptedRequestId(), registry);
        assertEquals(UNKNOWN, result.submissionStatus());
        assertTrue(result.outcomeSaved());
        verify(submissions).recordOutcome(eq(request.acceptedRequestId()), argThat(outcome -> outcome.submissionStatus() == UNKNOWN));
    }

    @Test
    void previousAmbiguousAttemptIsReconciledWithoutSendingAgain() throws Exception {
        when(submissions.beginSubmission(any())).thenReturn(false);
        when(submissions.findOutcome(any())).thenReturn(new BlockchainSubmissionOutcome(UNKNOWN, null, "Timeout", true));
        when(registry.findRegistrationTransaction(anyString())).thenThrow(new java.io.IOException("Not found"));
        assertEquals(UNKNOWN, service.submitReceipt(request.acceptedRequestId(), registry).submissionStatus());
        verify(registry, never()).submitReceipt(anyString());
        var recovered = new BlockchainReference(BigInteger.ONE, "0x" + "11".repeat(20), "0x" + "22".repeat(32));
        doReturn(recovered.transactionHash()).when(registry).findRegistrationTransaction(anyString());
        when(registry.reference(recovered.transactionHash())).thenReturn(recovered);
        assertEquals(recovered, service.submitReceipt(request.acceptedRequestId(), registry).reference());
        verify(registry, never()).submitReceipt(anyString());
    }

    @Test
    void returnedReferenceSurvivesDatabaseFailureInTheResponse() throws Exception {
        var reference = new BlockchainReference(BigInteger.ONE, "0x" + "11".repeat(20), "0x" + "22".repeat(32));
        when(registry.submitReceipt(anyString())).thenReturn(Optional.of(reference.transactionHash()));
        when(registry.reference(reference.transactionHash())).thenReturn(reference);
        doThrow(new DataAccessResourceFailureException("Offline")).when(submissions).recordOutcome(any(), any());
        var result = service.submitReceipt(request.acceptedRequestId(), registry);
        assertEquals(SUBMITTED, result.submissionStatus());
        assertEquals(reference, result.reference());
        assertFalse(result.outcomeSaved());
    }
}
