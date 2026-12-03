package ee.ut.proofofprompt.proof_of_prompt.workflow;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.*;
import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import ee.ut.proofofprompt.proof_of_prompt.persistence.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.security.KeyPairGenerator;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AutomaticSubmissionTest {
    @Test
    void bothBranchesStartAfterAcceptanceAndModelFailureDoesNotCancelSubmission() throws Exception {
        var evidence = mock(AcceptedRequestEvidenceRepository.class);
        var executions = mock(ModelExecutionRepository.class);
        var model = mock(GroqChatClient.class);
        var registration = mock(ReceiptRegistrationService.class);
        var registry = mock(ReceiptRegistryClient.class);
        var accepted = new CountDownLatch(1);
        var branchesStarted = new CountDownLatch(2);
        doAnswer(call -> { accepted.countDown(); return null; }).when(evidence).saveAcceptedRequestEvidence(any());
        when(model.callModel(anyString(), any())).thenAnswer(call -> {
            assertEquals(0, accepted.getCount());
            branchesStarted.countDown();
            assertTrue(branchesStarted.await(5, TimeUnit.SECONDS), "Both external branches must run concurrently");
            return ModelExecutionOutcome.failed("Model unavailable");
        });
        var submission = new BlockchainSubmissionOutcome(BlockchainSubmissionOutcome.Status.SUBMITTED,
                new BlockchainReference(java.math.BigInteger.ONE, "0x" + "11".repeat(20), "0x" + "22".repeat(32)), "Submitted", true);
        when(registration.submitReceipt(any(), eq(registry))).thenAnswer(call -> {
            assertEquals(0, accepted.getCount());
            branchesStarted.countDown();
            assertTrue(branchesStarted.await(5, TimeUnit.SECONDS));
            return submission;
        });
        var signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var service = new RequestProcessingService(new RequestAcceptanceReceiptIssuer(signer.getPrivate(), "test-key", Clock.systemUTC()),
                    evidence, model, executions, "test-model", registration, registry, executor);
            var result = service.acceptAndCallModel(List.of(new InputMessage(MessageRole.USER, "Question")));
            assertEquals(ModelExecutionStatus.FAILED, result.modelExecution().executionStatus());
            assertEquals(submission, result.blockchainSubmission());
            verify(registration).submitReceipt(result.signedReceipt().receiptBody().acceptedRequestId(), registry);
        }
    }

    @Test
    void blockchainFailureKeepsTheModelResponseAndAcceptanceFailureCallsNeitherService() throws Exception {
        var evidence = mock(AcceptedRequestEvidenceRepository.class);
        var model = mock(GroqChatClient.class);
        var registration = mock(ReceiptRegistrationService.class);
        var registry = mock(ReceiptRegistryClient.class);
        when(model.callModel(anyString(), any())).thenReturn(ModelExecutionOutcome.succeeded("Answer"));
        when(registration.submitReceipt(any(), eq(registry))).thenReturn(new BlockchainSubmissionOutcome(
                BlockchainSubmissionOutcome.Status.FAILED, null, "Node offline", true));
        var signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var service = new RequestProcessingService(new RequestAcceptanceReceiptIssuer(signer.getPrivate(), "test-key", Clock.systemUTC()),
                evidence, model, mock(ModelExecutionRepository.class), "test-model", registration, registry, Runnable::run);
        var messages = List.of(new InputMessage(MessageRole.USER, "Question"));
        var result = service.acceptAndCallModel(messages);
        assertEquals("Answer", result.modelExecution().modelResponse());
        assertEquals(BlockchainSubmissionOutcome.Status.FAILED, result.blockchainSubmission().submissionStatus());
        clearInvocations(model, registration);
        doThrow(new DataAccessResourceFailureException("offline")).when(evidence).saveAcceptedRequestEvidence(any());
        assertThrows(DataAccessResourceFailureException.class, () -> service.acceptAndCallModel(messages));
        verifyNoInteractions(model, registration);
    }
}
