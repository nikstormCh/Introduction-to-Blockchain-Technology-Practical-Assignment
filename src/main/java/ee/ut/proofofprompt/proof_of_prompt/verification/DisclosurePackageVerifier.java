package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainReference;
import ee.ut.proofofprompt.proof_of_prompt.crypto.MerkleTree;
import ee.ut.proofofprompt.proof_of_prompt.crypto.ReceiptSignatureVerifier;
import ee.ut.proofofprompt.proof_of_prompt.crypto.SignedReceiptHasher;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.util.UUID;

import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.checked;

public final class DisclosurePackageVerifier {
    @FunctionalInterface
    public interface RegistrationCheck {
        VerificationResult verify(BlockchainReference reference, String receiptHash) throws IOException, InterruptedException;
    }

    public VerificationResult verify(String input, UUID expectedRequestId, PublicKey trustedKey, RegistrationCheck registration) {
        DisclosurePackage evidence;
        try {
            evidence = DisclosurePackageJson.read(input);
        } catch (IllegalArgumentException malformed) {
            return checked(INVALID, malformed.getMessage());
        }
        var receipt = evidence.signedReceipt();
        try {
            if (!ReceiptSignatureVerifier.verifyReceiptSignature(receipt, trustedKey))
                return checked(INVALID, "Receipt signature does not match the trusted service key");
        } catch (GeneralSecurityException failure) {
            return checked(ERROR, "Cannot use the configured signature algorithm or public key");
        }
        var body = receipt.receiptBody();
        if (!body.recordsAcceptanceOf(expectedRequestId))
            return checked(INVALID, "Receipt does not record acceptance of the expected request");
        var disclosure = evidence.disclosure();
        if (!MerkleTree.verify(disclosure.message(), disclosure.proof(), body.requestMessagesMerkleRoot(), body.messageCountInRequest()))
            return checked(INVALID, "Message or Merkle proof does not match the signed request");
        if (evidence.blockchainReference().isEmpty())
            return checked(ERROR, "Signature, request and message verified. No blockchain reference available");
        try {
            return registration.verify(evidence.blockchainReference().get(), SignedReceiptHasher.computeSignedReceiptHash(receipt));
        } catch (IOException failure) {
            return checked(ERROR, "Signature, request and message verified. Blockchain check failed: " + failure.getMessage());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return checked(ERROR, "Blockchain check interrupted");
        }
    }
}
