package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** JSON-RPC client for a registry on a node that can sign for the configured publisher. */
public final class ReceiptRegistryClient {
    // First four bytes of Keccak-256 of each Solidity function signature.
    static final String REGISTER = "0xe1fa8e84"; // register(bytes32)
    private static final String CONTAINS = "0x1d1a696d"; // contains(bytes32)
    private static final String PUBLISHER = "0x8c72c54e"; // publisher()
    private static final String FALSE_WORD = "0x" + "0".repeat(64);
    private static final String TRUE_WORD = "0x" + "0".repeat(63) + "1";
    private final BlockchainRpcClient node;
    private final JsonMapper json;
    private final BigInteger chainId;
    private final String registry;
    private final String publisher;

    public record Confirmation(String transactionHash, BigInteger blockNumber, BigInteger gasUsed) {}

    public ReceiptRegistryClient(HttpClient http, JsonMapper json, URI endpoint, BigInteger chainId,
                                 String registry, String publisher) {
        this.node = new BlockchainRpcClient(http, json, endpoint);
        this.json = json;
        if (chainId.signum() <= 0) throw new IllegalArgumentException("Expected a positive chain ID");
        this.chainId = chainId;
        this.registry = requireAddress(registry);
        this.publisher = requireAddress(publisher);
    }

    /** Returns empty when a previous publication is already visible in this registry. */
    public Optional<Confirmation> registerReceipt(String signedReceiptHash) throws IOException, InterruptedException {
        var submitted = submitReceipt(signedReceiptHash);
        if (submitted.isEmpty()) return Optional.empty();
        return Optional.of(confirmRegistration(submitted.orElseThrow(), signedReceiptHash));
    }

    Confirmation confirmRegistration(String txHash, String signedReceiptHash) throws IOException, InterruptedException {
        var confirmation = awaitConfirmation(txHash);
        if (!contains(signedReceiptHash)) {
            throw new IOException("Receipt hash absent from configured registry after transaction " + txHash);
        }
        return confirmation;
    }

    public Optional<String> submitReceipt(String signedReceiptHash) throws IOException, InterruptedException {
        if (signedReceiptHash == null || !signedReceiptHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Expected the lowercase SHA-256 digest of a signed receipt");
        }
        checkDeployment();
        if (contains(signedReceiptHash)) return Optional.empty();

        var transaction = json.createObjectNode().put("from", publisher).put("to", registry)
                .put("data", REGISTER + signedReceiptHash);
        var gas = BlockchainRpcClient.quantity(node.rpc("eth_estimateGas", List.of(transaction)));
        transaction.put("gas", "0x" + gas.toString(16));
        try {
            String txHash = node.rpc("eth_sendTransaction", List.of(transaction)).asString("");
            if (!txHash.matches("0x[0-9a-fA-F]{64}")) throw new IOException("Node returned an invalid transaction hash");
            return Optional.of(txHash);
        } catch (IOException | InterruptedException uncertain) {
            if (uncertain instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ReceiptSubmissionUncertainException(uncertain);
        }
    }

    // A registration made before the database migration already has a unique indexed event.
    public String findRegistrationTransaction(String signedReceiptHash) throws IOException, InterruptedException {
        var filter = Map.of("address", registry, "fromBlock", "earliest", "toBlock", "latest",
                "topics", List.of(ReceiptRegistrationVerifier.REGISTERED_EVENT, "0x" + signedReceiptHash));
        var logs = node.rpc("eth_getLogs", List.of(filter));
        if (!logs.isArray() || logs.size() != 1)
            throw new IOException("Expected one registration event for the signed receipt");
        return logs.get(0).path("transactionHash").asString("");
    }

    void checkDeployment() throws IOException, InterruptedException {
        BigInteger actualChainId = BlockchainRpcClient.quantity(node.rpc("eth_chainId", List.of()));
        if (!chainId.equals(actualChainId)) throw new IOException("Unexpected chain ID " + actualChainId);
        String code = node.rpc("eth_getCode", List.of(registry, "latest")).asString("");
        if (!code.matches("0x[0-9a-fA-F]+") || code.length() % 2 != 0) {
            throw new IOException("No contract code at " + registry);
        }
        String expectedPublisher = "0x" + "0".repeat(24) + publisher.substring(2);
        if (!expectedPublisher.equalsIgnoreCase(call(PUBLISHER))) {
            throw new IOException("Registry publisher differs from the configured account");
        }
    }

    private boolean contains(String hash) throws IOException, InterruptedException {
        String word = call(CONTAINS + hash);
        if (TRUE_WORD.equals(word)) return true;
        if (FALSE_WORD.equals(word)) return false;
        throw new IOException("Registry returned an invalid contains(bytes32) result");
    }

    private String call(String data) throws IOException, InterruptedException {
        return node.rpc("eth_call", List.of(Map.of("to", registry, "data", data), "latest")).asString("");
    }

    BlockchainReference reference(String transactionHash) {
        return new BlockchainReference(chainId, registry, transactionHash);
    }

    private Confirmation awaitConfirmation(String txHash) throws IOException, InterruptedException {
        long start = System.nanoTime();
        do {
            var receipt = node.rpc("eth_getTransactionReceipt", List.of(txHash));
            if (!receipt.isNull()) {
                if (!txHash.equalsIgnoreCase(receipt.path("transactionHash").asString(""))
                        || !registry.equalsIgnoreCase(receipt.path("to").asString(""))
                        || !publisher.equalsIgnoreCase(receipt.path("from").asString(""))) {
                    throw new IOException("Mismatched transaction receipt for " + txHash);
                }
                if (!BigInteger.ONE.equals(BlockchainRpcClient.quantity(receipt.path("status")))) {
                    throw new IOException("Registration transaction failed: " + txHash);
                }
                return new Confirmation(txHash, BlockchainRpcClient.quantity(receipt.path("blockNumber")), BlockchainRpcClient.quantity(receipt.path("gasUsed")));
            }
            Thread.sleep(500);
        } while (System.nanoTime() - start < Duration.ofSeconds(60).toNanos());
        throw new IOException("Timed out waiting for transaction " + txHash);
    }

    private static String requireAddress(String address) {
        if (address == null || !address.matches("0x[0-9a-fA-F]{40}") || address.equals("0x" + "0".repeat(40))) {
            throw new IllegalArgumentException("Expected a nonzero Ethereum address");
        }
        return address;
    }
}
