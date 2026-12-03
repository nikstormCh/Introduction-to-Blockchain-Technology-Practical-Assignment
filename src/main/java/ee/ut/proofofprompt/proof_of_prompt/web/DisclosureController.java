package ee.ut.proofofprompt.proof_of_prompt.web;

import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidence;
import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidenceRepository;
import ee.ut.proofofprompt.proof_of_prompt.persistence.BlockchainReferenceRepository;
import ee.ut.proofofprompt.proof_of_prompt.persistence.BlockchainSubmissionRepository;
import ee.ut.proofofprompt.proof_of_prompt.verification.DisclosurePackage;
import ee.ut.proofofprompt.proof_of_prompt.verification.DisclosurePackageJson;
import ee.ut.proofofprompt.proof_of_prompt.crypto.CanonicalReceiptEncoder;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@Profile("model-request")
public class DisclosureController {
    private final AcceptedRequestEvidenceRepository evidence;
    private final BlockchainReferenceRepository references;
    private final BlockchainSubmissionRepository submissions;
    private final JsonMapper json;
    private final ee.ut.proofofprompt.proof_of_prompt.workflow.ModelExecutionRepository executions;

    public DisclosureController(AcceptedRequestEvidenceRepository evidence, BlockchainReferenceRepository references,
                                BlockchainSubmissionRepository submissions, JsonMapper json,
                                ee.ut.proofofprompt.proof_of_prompt.workflow.ModelExecutionRepository executions) {
        this.evidence = evidence;
        this.references = references;
        this.submissions = submissions;
        this.json = json;
        this.executions = executions;
    }

    private AcceptedRequestEvidence find(UUID requestId) {
        return evidence.findAcceptedRequestEvidence(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored request evidence not found"));
    }

    @GetMapping(path = "/api/requests/{requestId}", produces = "application/json;charset=UTF-8")
    public ObjectNode request(@PathVariable UUID requestId) {
        var stored = find(requestId);
        var result = json.createObjectNode().put("acceptedRequestId", requestId.toString());
        result.set("signedReceipt", json.readTree(CanonicalReceiptEncoder.encodeSignedReceipt(stored.signedReceipt())));
        result.set("blockchainSubmission", json.valueToTree(submissions.findOutcome(requestId)));
        executions.findOutcome(requestId).ifPresent(outcome -> result.set("modelExecution", json.valueToTree(outcome)));
        var messages = result.putArray("messages");
        for (var message : stored.committedRequest().messages()) {
            messages.addObject().put("position", message.position()).put("role", message.role().name());
        }
        return result;
    }

    @GetMapping("/api/requests/{requestId}/disclosures/{position}")
    public ResponseEntity<byte[]> export(@PathVariable UUID requestId, @PathVariable int position) {
        var stored = find(requestId);
        if (position < 0 || position >= stored.committedRequest().messageCount())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored message position not found");
        var disclosure = new DisclosurePackage(stored.committedRequest().disclose(position), stored.signedReceipt(), references.findReference(requestId));
        return ResponseEntity.ok().contentType(new MediaType("application", "json", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"disclosure-" + requestId + "-" + position + ".json\"")
                .body(DisclosurePackageJson.write(disclosure).getBytes(StandardCharsets.UTF_8));
    }
}
