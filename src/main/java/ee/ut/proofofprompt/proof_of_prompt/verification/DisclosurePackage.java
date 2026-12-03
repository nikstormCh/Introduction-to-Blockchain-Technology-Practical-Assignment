package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainReference;
import ee.ut.proofofprompt.proof_of_prompt.crypto.Disclosure;
import ee.ut.proofofprompt.proof_of_prompt.crypto.SignedRequestAcceptanceReceipt;

import java.util.Objects;
import java.util.Optional;

public record DisclosurePackage(Disclosure disclosure, SignedRequestAcceptanceReceipt signedReceipt,
                                Optional<BlockchainReference> blockchainReference) {
    public DisclosurePackage {
        Objects.requireNonNull(disclosure);
        Objects.requireNonNull(signedReceipt);
        Objects.requireNonNull(blockchainReference);
    }
}
