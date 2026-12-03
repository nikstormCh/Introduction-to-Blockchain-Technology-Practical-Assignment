package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.ReceiptRegistrationVerifier;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.MalformedInputException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.time.Duration;
import java.util.UUID;

import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.checked;

/** Standalone entry point. The only external service it uses is the investigator's blockchain node. */
public final class VerifyDisclosureCommand {
    private VerifyDisclosureCommand() {}

    public static void main(String[] args) {
        VerificationResult result;
        try {
            result = verify(args);
        } catch (MalformedInputException invalidUtf8) {
            result = checked(INVALID, "Disclosure package is not UTF-8");
        } catch (Exception failure) {
            result = checked(ERROR, "Cannot complete verification: " + failure.getMessage());
        }
        var json = JsonMapper.builder().build();
        System.out.println(json.createObjectNode().put("status", result.status().name())
                .put("checkedAtUtc", result.checkedAtUtc().toString()).put("explanation", result.explanation()));
        System.exit(switch (result.status()) { case VALID -> 0; case INVALID -> 1; case PENDING -> 2; case ERROR -> 3; });
    }

    private static VerificationResult verify(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected package file, expected request UUID and trusted certificate or DER public key file");
        UUID requestId = UUID.fromString(args[1]);
        if (!requestId.toString().equals(args[1])) throw new IllegalArgumentException("Expected canonical request UUID");
        var settings = System.getenv();
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            PublicKey publicKey = readTrustedKey(Path.of(args[2]));
            String input = Files.readString(Path.of(args[0]));
            return new DisclosurePackageVerifier().verify(input, requestId, publicKey, (reference, digest) -> {
                var registry = new ReceiptRegistrationVerifier(http,
                        URI.create(settings.getOrDefault("PROOF_BLOCKCHAIN_RPC_URL", "http://127.0.0.1:8545")),
                        new BigInteger(settings.getOrDefault("PROOF_BLOCKCHAIN_CHAIN_ID", "31337")),
                        settings.get("PROOF_BLOCKCHAIN_REGISTRY_ADDRESS"),
                        Integer.parseInt(settings.getOrDefault("PROOF_BLOCKCHAIN_CONFIRMATIONS", "1")));
                return registry.verify(reference, digest);
            });
        }
    }

    private static PublicKey readTrustedKey(Path path) throws Exception {
        return TrustedReceiptKey.read(Files.readAllBytes(path));
    }
}
