package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import java.math.BigInteger;
import java.util.Locale;

public record BlockchainReference(BigInteger chainId, String registryAddress, String transactionHash) {
    public BlockchainReference {
        if (chainId == null || chainId.signum() <= 0 || chainId.bitLength() > 256)
            throw new IllegalArgumentException("Invalid chain ID");
        if (registryAddress == null || !registryAddress.matches("0x[0-9a-fA-F]{40}") || registryAddress.equals("0x" + "0".repeat(40)))
            throw new IllegalArgumentException("Invalid registry address");
        if (transactionHash == null || !transactionHash.matches("0x[0-9a-fA-F]{64}"))
            throw new IllegalArgumentException("Invalid transaction hash");
        registryAddress = registryAddress.toLowerCase(Locale.ROOT);
        transactionHash = transactionHash.toLowerCase(Locale.ROOT);
    }
}
