package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.List;

import static ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainRpcClient.quantity;
import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.checked;

public final class ReceiptRegistrationVerifier {
    // Keccak-256 of ReceiptRegistered(bytes32)
    static final String REGISTERED_EVENT = "0xaa4d167d637119f7afba1cfe74d04a76902704dd3a975282b3d2650b83cfa520";
    private final BlockchainRpcClient node;
    private final BigInteger chainId;
    private final String registryAddress;
    private final int requiredConfirmations;

    public ReceiptRegistrationVerifier(HttpClient http, URI endpoint, BigInteger chainId, String registryAddress, int requiredConfirmations) {
        if (chainId.signum() <= 0 || requiredConfirmations < 1 || registryAddress == null
                || !registryAddress.matches("0x[0-9a-fA-F]{40}") || registryAddress.equals("0x" + "0".repeat(40)))
            throw new IllegalArgumentException("Invalid trusted registry configuration");
        this.node = new BlockchainRpcClient(http, JsonMapper.builder().build(), endpoint);
        this.chainId = chainId;
        this.registryAddress = registryAddress;
        this.requiredConfirmations = requiredConfirmations;
    }

    public VerificationResult verify(BlockchainReference reference, String receiptHash) throws IOException, InterruptedException {
        if (!chainId.equals(reference.chainId()) || !registryAddress.equalsIgnoreCase(reference.registryAddress()))
            return checked(INVALID, "Reference identifies a different network or registry");
        if (!chainId.equals(quantity(node.rpc("eth_chainId", List.of()))))
            throw new IOException("RPC endpoint serves a different network");

        String hash = reference.transactionHash();
        var transaction = node.rpc("eth_getTransactionByHash", List.of(hash));
        if (transaction.isNull()) return checked(ERROR, "Node cannot find the referenced transaction");
        if (!hash.equalsIgnoreCase(transaction.path("hash").asString("")))
            throw new IOException("Node returned a different transaction");
        if (!registryAddress.equalsIgnoreCase(transaction.path("to").asString(""))
                || !(ReceiptRegistryClient.REGISTER + receiptHash).equalsIgnoreCase(transaction.path("input").asString("")))
            return checked(INVALID, "Referenced transaction does not register this receipt in the expected registry");

        var receipt = node.rpc("eth_getTransactionReceipt", List.of(hash));
        if (receipt.isNull()) {
            if (transaction.path("blockNumber").isNull() && transaction.path("blockHash").isNull())
                return checked(PENDING, "Matching registration transaction is waiting for inclusion");
            return checked(ERROR, "Node has no execution receipt for the mined transaction");
        }
        if (!hash.equalsIgnoreCase(receipt.path("transactionHash").asString(""))
                || !registryAddress.equalsIgnoreCase(receipt.path("to").asString("")))
            throw new IOException("Inconsistent transaction receipt");
        BigInteger status = quantity(receipt.path("status"));
        if (status.equals(BigInteger.ZERO)) return checked(ERROR, "Registration transaction failed");
        if (!status.equals(BigInteger.ONE)) throw new IOException("Unrecognized transaction status");
        String blockHash = receipt.path("blockHash").asString("");
        BigInteger height = quantity(receipt.path("blockNumber"));
        if (!blockHash.matches("0x[0-9a-fA-F]{64}") || !height.equals(quantity(transaction.path("blockNumber")))
                || !blockHash.equalsIgnoreCase(transaction.path("blockHash").asString("")))
            throw new IOException("Inconsistent transaction block");
        var logs = receipt.path("logs");
        if (!logs.isArray()) throw new IOException("Missing transaction logs");
        boolean found = false;
        for (JsonNode log : logs) {
            var topics = log.path("topics");
            if (registryAddress.equalsIgnoreCase(log.path("address").asString("")) && topics.isArray() && topics.size() == 2
                    && REGISTERED_EVENT.equalsIgnoreCase(topics.get(0).asString(""))
                    && ("0x" + receiptHash).equalsIgnoreCase(topics.get(1).asString(""))
                    && hash.equalsIgnoreCase(log.path("transactionHash").asString(""))
                    && blockHash.equalsIgnoreCase(log.path("blockHash").asString("")) && !log.path("removed").asBoolean(false)) {
                found = true;
                break;
            }
        }
        BigInteger head = quantity(node.rpc("eth_blockNumber", List.of()));
        var block = node.rpc("eth_getBlockByNumber", List.of("0x" + height.toString(16), false));
        if (head.compareTo(height) < 0 || !blockHash.equalsIgnoreCase(block.path("hash").asString("")))
            throw new IOException("Transaction block is no longer in the observed canonical chain");
        if (!found) return checked(INVALID, "Transaction has no matching ReceiptRegistered event");
        BigInteger confirmations = head.subtract(height).add(BigInteger.ONE);
        if (confirmations.compareTo(BigInteger.valueOf(requiredConfirmations)) < 0)
            return checked(PENDING, "Registration has " + confirmations + " of " + requiredConfirmations + " required confirmations");
        return checked(VALID, "Signed acceptance and message inclusion verified. Receipt registration confirmed (" + confirmations + "/" + requiredConfirmations + ")");
    }
}
