package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainReference;
import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class DisclosurePackageVerifierTest {
    private final KeyPair key = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    private final CommittedRequest request = new CommitmentService().commit(List.of(
            new InputMessage(MessageRole.SYSTEM, "hidden policy"), new InputMessage(MessageRole.USER, "selected text")));
    private final SignedRequestAcceptanceReceipt receipt = new RequestAcceptanceReceiptIssuer(key.getPrivate(), "test-key",
            Clock.systemUTC()).issueSignedReceipt(request, "test-model");
    private final DisclosurePackageVerifier verifier = new DisclosurePackageVerifier();
    private final BlockchainReference reference = new BlockchainReference(BigInteger.ONE, "0x" + "11".repeat(20), "0x" + "22".repeat(32));
    private final DisclosurePackageVerifier.RegistrationCheck noRpc = (ref, hash) -> fail("Unexpected blockchain read");

    DisclosurePackageVerifierTest() throws Exception {}

    private String encode(Optional<BlockchainReference> anchor) {
        return DisclosurePackageJson.write(new DisclosurePackage(request.disclose(1), receipt, anchor));
    }

    @Test
    void revealsOnlySelectedMessageAndChecksOriginalReceiptHash() {
        String json = encode(Optional.of(reference));
        assertFalse(json.contains("hidden policy"));
        assertFalse(json.contains(request.messages().getFirst().randomValue()));
        assertEquals(VALID, verifier.verify(json, request.acceptedRequestId(), key.getPublic(), (ref, hash) -> {
            assertEquals(reference, ref);
            assertEquals(SignedReceiptHasher.computeSignedReceiptHash(receipt), hash);
            return VerificationResult.checked(VALID, "confirmed");
        }).status());
        assertEquals(ERROR, verifier.verify(encode(Optional.empty()), request.acceptedRequestId(), key.getPublic(), noRpc).status());
    }

    @Test
    void detectsIndependentChangesBeforeContactingTheNode() throws Exception {
        String json = encode(Optional.of(reference));
        var document = JsonMapper.builder().build().readTree(json);
        String signature = receipt.receiptSignatureBase64();
        var modified = List.of(json.replace("selected text", "altered text"), json.replace("\"USER\"", "\"SYSTEM\""),
                json.replace("\"position\":1", "\"position\":0"), json.replace(request.messages().getLast().randomValue(), "aa".repeat(32)),
                json.replace("\"LEFT\"", "\"RIGHT\""), json.replace("test-model", "other-model"),
                json.replace(signature, (signature.startsWith("A") ? "B" : "A") + signature.substring(1)),
                json.replace("ACCEPTED", "REJECTED"), json.replace("\"position\":1", "\"position\":0,\"position\":1"),
                json.replace("\"position\":1", "\"position\":\"1\""), json.replace("\"position\":1", "\"extra\":0,\"position\":1"),
                json + "{}", json.replace(document.get("signedReceipt").get("requestAcceptedAtUtc").asString(),
                        receipt.receiptBody().requestAcceptedAtUtc().toString().replace("Z", "+00:00")));
        for (String change : modified) {
            assertNotEquals(json, change);
            assertEquals(INVALID, verifier.verify(change, request.acceptedRequestId(), key.getPublic(), noRpc).status());
        }
        assertEquals(INVALID, verifier.verify(json, UUID.randomUUID(), key.getPublic(), noRpc).status());
        var other = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        assertEquals(INVALID, verifier.verify(json, request.acceptedRequestId(), other.getPublic(), noRpc).status());
    }
}
