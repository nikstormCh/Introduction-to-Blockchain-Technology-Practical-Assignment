package ee.ut.proofofprompt.proof_of_prompt.web;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.ReceiptRegistrationVerifier;
import ee.ut.proofofprompt.proof_of_prompt.verification.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.checked;

@RestController
@Profile({"model-request", "investigator"})
public class VerificationController {
    private final Environment settings;
    private final JsonMapper json;

    public VerificationController(Environment settings, JsonMapper json) {
        this.settings = settings;
        this.json = json;
    }

    @GetMapping("/api/interface")
    public ObjectNode interfaceSettings() {
        return json.createObjectNode().put("operator", settings.matchesProfiles("model-request"))
                .put("chainId", settings.getProperty("PROOF_BLOCKCHAIN_CHAIN_ID", "31337"))
                .put("registryAddress", settings.getProperty("PROOF_BLOCKCHAIN_REGISTRY_ADDRESS", ""))
                .put("confirmations", settings.getProperty("PROOF_BLOCKCHAIN_CONFIRMATIONS", "1"));
    }

    @PostMapping(path = "/api/verifications", consumes = "multipart/form-data", produces = "application/json;charset=UTF-8")
    public ObjectNode verify(@RequestParam("package") MultipartFile evidence,
                             @RequestParam("certificate") MultipartFile certificate,
                             @RequestParam("expectedRequestId") String expectedRequestId) {
        VerificationResult result;
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            UUID requestId = UUID.fromString(expectedRequestId);
            if (!requestId.toString().equals(expectedRequestId)) throw new IllegalArgumentException("Expected a canonical request UUID");
            var key = TrustedReceiptKey.read(certificate.getBytes());
            String input = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(evidence.getBytes())).toString();
            result = new DisclosurePackageVerifier().verify(input, requestId, key, (reference, hash) -> {
                var verifier = new ReceiptRegistrationVerifier(http,
                        URI.create(settings.getProperty("PROOF_BLOCKCHAIN_RPC_URL", "http://127.0.0.1:8545")),
                        new BigInteger(settings.getProperty("PROOF_BLOCKCHAIN_CHAIN_ID", "31337")),
                        settings.getRequiredProperty("PROOF_BLOCKCHAIN_REGISTRY_ADDRESS"),
                        Integer.parseInt(settings.getProperty("PROOF_BLOCKCHAIN_CONFIRMATIONS", "1")));
                return verifier.verify(reference, hash);
            });
        } catch (CharacterCodingException malformed) {
            result = checked(INVALID, "Disclosure package is not UTF-8");
        } catch (Exception failure) {
            result = checked(ERROR, "Cannot complete verification: " + failure.getMessage());
        }
        return json.createObjectNode().put("status", result.status().name()).put("checkedAtUtc", result.checkedAtUtc().toString())
                .put("explanation", result.explanation());
    }
}
