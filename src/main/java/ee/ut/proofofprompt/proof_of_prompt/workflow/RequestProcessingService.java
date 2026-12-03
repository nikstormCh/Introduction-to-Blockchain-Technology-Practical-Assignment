package ee.ut.proofofprompt.proof_of_prompt.workflow;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainSubmissionOutcome;
import ee.ut.proofofprompt.proof_of_prompt.blockchain.ReceiptRegistrationService;
import ee.ut.proofofprompt.proof_of_prompt.blockchain.ReceiptRegistryClient;
import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidence;
import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidenceRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.GeneralSecurityException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class RequestProcessingService {
    private final RequestAcceptanceReceiptIssuer receiptIssuer;
    private final AcceptedRequestEvidenceRepository evidenceRepository;
    private final GroqChatClient groqClient;
    private final ModelExecutionRepository executionRepository;
    private final ReceiptRegistrationService registrationService;
    private final ReceiptRegistryClient registryClient;
    private final Executor externalCalls;
    private final CommitmentService commitmentService = new CommitmentService();
    private final String selectedModelId;

    public RequestProcessingService(RequestAcceptanceReceiptIssuer receiptIssuer,
                                    AcceptedRequestEvidenceRepository evidenceRepository, GroqChatClient groqClient,
                                    ModelExecutionRepository executionRepository, String selectedModelId,
                                    ReceiptRegistrationService registrationService, ReceiptRegistryClient registryClient,
                                    Executor externalCalls) {
        this.receiptIssuer = receiptIssuer;
        this.evidenceRepository = evidenceRepository;
        this.groqClient = groqClient;
        this.executionRepository = executionRepository;
        this.selectedModelId = selectedModelId;
        this.registrationService = registrationService;
        this.registryClient = registryClient;
        this.externalCalls = externalCalls;
    }

    /** Model-only entry point retained for the step 4 demos. The web application uses the full constructor. */
    public RequestProcessingService(RequestAcceptanceReceiptIssuer receiptIssuer,
                                    AcceptedRequestEvidenceRepository evidenceRepository, GroqChatClient groqClient,
                                    ModelExecutionRepository executionRepository, String selectedModelId) {
        this(receiptIssuer, evidenceRepository, groqClient, executionRepository, selectedModelId, null, null, Runnable::run);
    }

    private record ModelResult(ModelExecutionOutcome outcome, boolean saved) {}

    // The acceptance transaction commits before either external operation starts.
    @Transactional(propagation = Propagation.NEVER)
    public ProcessedRequest acceptAndCallModel(List<InputMessage> finalOrderedMessages) throws GeneralSecurityException {
        var committedRequest = commitmentService.commit(finalOrderedMessages);
        var signedReceipt = receiptIssuer.issueSignedReceipt(committedRequest, selectedModelId);
        evidenceRepository.saveAcceptedRequestEvidence(new AcceptedRequestEvidence(committedRequest, signedReceipt));

        var model = CompletableFuture.supplyAsync(() -> callAndRecordModel(committedRequest, signedReceipt), externalCalls);
        var submission = CompletableFuture.supplyAsync(() -> registrationService == null
                ? new BlockchainSubmissionOutcome(BlockchainSubmissionOutcome.Status.NOT_STARTED, null, "Model-only demo invocation", false)
                : registrationService.submitReceipt(committedRequest.acceptedRequestId(), registryClient), externalCalls);
        var modelResult = model.join();
        BlockchainSubmissionOutcome submissionResult = submission.join();
        return new ProcessedRequest(signedReceipt, modelResult.outcome(), modelResult.saved(), submissionResult);
    }

    private ModelResult callAndRecordModel(CommittedRequest request, SignedRequestAcceptanceReceipt receipt) {
        ModelExecutionOutcome outcome;
        try {
            outcome = groqClient.callModel(receipt.receiptBody().selectedModelId(), request);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            outcome = ModelExecutionOutcome.failed("Model call was interrupted");
        }
        try {
            executionRepository.recordFinalOutcome(request.acceptedRequestId(), outcome);
            return new ModelResult(outcome, true);
        } catch (DataAccessException | TransactionException failure) {
            return new ModelResult(outcome, false);
        }
    }
}
