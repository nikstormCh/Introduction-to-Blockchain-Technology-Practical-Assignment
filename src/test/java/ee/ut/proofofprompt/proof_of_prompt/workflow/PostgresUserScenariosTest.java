package ee.ut.proofofprompt.proof_of_prompt.workflow;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.*;
import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import ee.ut.proofofprompt.proof_of_prompt.persistence.*;
import ee.ut.proofofprompt.proof_of_prompt.web.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.*;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "PROOF_RESTART_PHASE", matches = "write")
class PostgresUserScenariosTest {
    @Autowired AcceptedRequestEvidenceRepository evidence;
    @Autowired ModelExecutionRepository executions;
    @Autowired ReceiptRegistrationService registration;
    @Autowired BlockchainSubmissionRepository submissions;
    @Autowired BlockchainReferenceRepository references;
    @Autowired JsonMapper json;
    @Autowired Environment environment;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @EnabledIfEnvironmentVariable(named = "PROOF_TEST_BLOCKCHAIN", matches = "true")
    void submitExportVerifyWithRealRegistry(boolean modelFails) throws Exception {
        checkScenarios(modelFails, false);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "PROOF_TEST_BLOCKCHAIN", matches = "true")
    void requestReturnsBeforeMiningAndVerifierReportsPending() throws Exception {
        try (var http = HttpClient.newHttpClient()) {
            rpc(http, "evm_setAutomine", List.of(false));
            try {
                checkScenarios(false, true);
            } finally {
                rpc(http, "evm_setAutomine", List.of(true));
                rpc(http, "evm_mine", List.of());
            }
        }
    }

    private void checkScenarios(boolean modelFails, boolean pending) throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var model = mock(GroqChatClient.class);
        when(model.callModel(anyString(), any())).thenReturn(modelFails
                ? ModelExecutionOutcome.failed("Test model failure") : ModelExecutionOutcome.succeeded("Test answer"));
        try (var http = HttpClient.newHttpClient(); var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var registry = new ReceiptRegistryClient(http, json, URI.create(environment.getRequiredProperty("PROOF_BLOCKCHAIN_RPC_URL")),
                    new BigInteger(environment.getRequiredProperty("PROOF_BLOCKCHAIN_CHAIN_ID")),
                    environment.getRequiredProperty("PROOF_BLOCKCHAIN_REGISTRY_ADDRESS"),
                    environment.getRequiredProperty("PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS"));
            var service = new RequestProcessingService(new RequestAcceptanceReceiptIssuer(keys.getPrivate(), "test-key", Clock.systemUTC()),
                    evidence, model, executions, "test-model", registration, registry, executor);
            var mvc = MockMvcBuilders.standaloneSetup(new RequestSubmissionController(service, json, "Private policy", ""),
                    new DisclosureController(evidence, references, submissions, json, executions),
                    new VerificationController(environment, json)).setControllerAdvice(new WebErrorHandler()).build();
            var response = mvc.perform(post("/api/requests").contentType("application/json").content("{\"text\":\"Selected instruction\"}"))
                    .andReturn().getResponse();
            assertEquals(201, response.getStatus());
            var result = json.readTree(response.getContentAsByteArray());
            UUID requestId = UUID.fromString(result.path("acceptedRequestId").asString());
            assertEquals("SUBMITTED", result.at("/blockchainSubmission/submissionStatus").asString());
            assertTrue(result.at("/blockchainSubmission/outcomeSaved").asBoolean());
            assertEquals(modelFails ? "FAILED" : "SUCCEEDED", result.at("/modelExecution/executionStatus").asString());
            assertEquals(result.at("/blockchainSubmission/reference/transactionHash").asString(),
                    references.findReference(requestId).orElseThrow().transactionHash());

            var lookup = mvc.perform(get("/api/requests/" + requestId)).andReturn().getResponse();
            assertEquals(200, lookup.getStatus());
            assertFalse(lookup.getContentAsString().contains("Private policy"));
            assertEquals(2, json.readTree(lookup.getContentAsByteArray()).path("messages").size());
            var exported = mvc.perform(get("/api/requests/" + requestId + "/disclosures/1")).andReturn().getResponse();
            assertEquals(200, exported.getStatus());
            assertTrue(exported.getHeader("Content-Disposition").startsWith("attachment"));
            assertFalse(exported.getContentAsString().contains("Private policy"));
            byte[] packageBytes = exported.getContentAsByteArray();
            var verification = mvc.perform(multipart("/api/verifications")
                    .file(new MockMultipartFile("package", "evidence.json", "application/json", packageBytes))
                    .file(new MockMultipartFile("certificate", "public.der", "application/octet-stream", keys.getPublic().getEncoded()))
                    .param("expectedRequestId", requestId.toString())).andReturn().getResponse();
            var verified = json.readTree(verification.getContentAsByteArray());
            assertEquals(pending ? "PENDING" : "VALID", verified.path("status").asString());
            assertFalse(verified.path("checkedAtUtc").asString().isBlank());
            assertEquals(404, mvc.perform(get("/api/requests/" + requestId + "/disclosures/99")).andReturn().getResponse().getStatus());
            byte[] altered = exported.getContentAsString().replace("Selected instruction", "Modified instruction")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            var invalid = mvc.perform(multipart("/api/verifications")
                    .file(new MockMultipartFile("package", "evidence.json", "application/json", altered))
                    .file(new MockMultipartFile("certificate", "public.der", "application/octet-stream", keys.getPublic().getEncoded()))
                    .param("expectedRequestId", requestId.toString())).andReturn().getResponse();
            assertEquals("INVALID", json.readTree(invalid.getContentAsByteArray()).path("status").asString());
        }
    }

    @Test
    void nodeFailureIsDurableAndDoesNotLoseAcceptance() throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var request = new CommitmentService().commit(List.of(new InputMessage(MessageRole.USER, "Stored despite node failure")));
        var receipt = new RequestAcceptanceReceiptIssuer(keys.getPrivate(), "test", Clock.systemUTC()).issueSignedReceipt(request, "test");
        evidence.saveAcceptedRequestEvidence(new AcceptedRequestEvidence(request, receipt));
        var registry = mock(ReceiptRegistryClient.class);
        when(registry.submitReceipt(anyString())).thenThrow(new java.io.IOException("Node offline"));
        var outcome = registration.submitReceipt(request.acceptedRequestId(), registry);
        assertEquals(BlockchainSubmissionOutcome.Status.FAILED, outcome.submissionStatus());
        assertTrue(outcome.outcomeSaved());
        assertEquals("Node offline", submissions.findOutcome(request.acceptedRequestId()).explanation());
        assertEquals(receipt, evidence.findSignedReceipt(request.acceptedRequestId()).orElseThrow());
    }

    private void rpc(HttpClient http, String method, List<?> parameters) throws Exception {
        var payload = Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", parameters);
        var response = http.send(HttpRequest.newBuilder(URI.create(environment.getRequiredProperty("PROOF_BLOCKCHAIN_RPC_URL")))
                .version(HttpClient.Version.HTTP_1_1).timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertFalse(json.readTree(response.body()).has("error"));
    }
}
