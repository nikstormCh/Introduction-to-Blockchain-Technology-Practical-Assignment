package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainReference;
import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** The wire receipt is the flat v1 object, including its signature. */
public final class DisclosurePackageJson {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private DisclosurePackageJson() {}

    public static String write(DisclosurePackage evidence) {
        return JSON.writeValueAsString(toJson(evidence));
    }

    private static ObjectNode toJson(DisclosurePackage evidence) {
        var result = JSON.createObjectNode().put("packageProtocolVersion", 1);
        result.set("message", JSON.valueToTree(evidence.disclosure().message()));
        result.set("proof", JSON.valueToTree(evidence.disclosure().proof()));
        result.set("signedReceipt", JSON.readTree(CanonicalReceiptEncoder.encodeSignedReceipt(evidence.signedReceipt())));
        evidence.blockchainReference().ifPresent(reference -> result.set("blockchainReference", JSON.valueToTree(reference)));
        return result;
    }

    public static DisclosurePackage read(String input) {
        try {
            JsonNode root = JSON.readTree(input);
            var message = JSON.treeToValue(root.required("message"), PromptMessage.class);
            var proof = JSON.treeToValue(root.required("proof"), MerkleProof.class);
            JsonNode receipt = root.required("signedReceipt");
            var body = new RequestAcceptanceReceiptBody(receipt.required("receiptProtocolVersion").intValue(),
                    UUID.fromString(receipt.required("receiptId").asString()),
                    UUID.fromString(receipt.required("acceptedRequestId").asString()),
                    receipt.required("selectedModelId").asString(), receipt.required("requestMessagesMerkleRoot").asString(),
                    receipt.required("messageCountInRequest").intValue(),
                    RequestAcceptanceStatus.valueOf(receipt.required("requestAcceptanceStatus").asString()),
                    Instant.parse(receipt.required("requestAcceptedAtUtc").asString()), receipt.required("receiptSigningKeyId").asString());
            var signedReceipt = new SignedRequestAcceptanceReceipt(body, receipt.required("receiptSignatureBase64").asString());
            var reference = Optional.ofNullable(root.get("blockchainReference"))
                    .map(node -> JSON.treeToValue(node, BlockchainReference.class));
            var evidence = new DisclosurePackage(new Disclosure(message, proof), signedReceipt, reference);
            // Compare the complete v1 schema including field types, canonical UUID/time strings and version.
            // Normal JSON whitespace and object member order do not affect this comparison.
            JsonNode expected = JSON.readTree(JSON.writeValueAsBytes(toJson(evidence)));
            if (!expected.equals(root)) throw new IllegalArgumentException("Noncanonical or unexpected fields");
            return evidence;
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("Invalid disclosure package structure or field value", invalid);
        }
    }
}
