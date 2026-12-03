package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ReceiptRegistryClientTest {
    private static final String REGISTRY = "0x" + "11".repeat(20);
    private static final String ACCOUNT = "0x" + "22".repeat(20);
    private static final String PUBLISHER_WORD = "0x" + "00".repeat(12) + ACCOUNT.substring(2);
    private static final String HASH = "566630fcf1f51451105fa8ced00977273b09dcef2fad24c48f1a5e97bede3f2c";
    private static final String TX = "0x" + "33".repeat(32);
    private static final String ABSENT = "0x" + "0".repeat(64);
    private static final String PRESENT = "0x" + "0".repeat(63) + "1";
    private final JsonMapper json = JsonMapper.builder().build();
    private final ConcurrentLinkedQueue<Object> replies = new ConcurrentLinkedQueue<>();
    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final HttpClient http = HttpClient.newHttpClient();
    private HttpServer server;
    private ReceiptRegistryClient client;
    private ReceiptRegistrationVerifier verifier;
    private final BlockchainReference reference = new BlockchainReference(BigInteger.valueOf(31337), REGISTRY, TX);
    private static final String BLOCK = "0x" + "44".repeat(32);

    @BeforeEach
    void startRpc() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                if (exchange.getRequestHeaders().containsKey("Upgrade")) {
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                var request = json.readTree(exchange.getRequestBody());
                requests.add(request);
                var envelope = json.createObjectNode().put("jsonrpc", "2.0").set("id", request.get("id"));
                Object result = replies.poll();
                if (result == null) envelope.putObject("error").put("message", "Unexpected RPC call");
                else envelope.set("result", json.valueToTree(result));
                byte[] body = json.writeValueAsBytes(envelope);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        verifier = new ReceiptRegistrationVerifier(http, uri, reference.chainId(), REGISTRY, 3);
        client = new ReceiptRegistryClient(http, json, uri, BigInteger.valueOf(31337), REGISTRY, ACCOUNT);
    }

    @AfterEach
    void stopRpc() {
        server.stop(0);
        http.close();
    }

    @Test
    void publishesStepTwoDigestAndChecksMinedState() throws Exception {
        replies.addAll(List.of("0x7a69", "0x6000", PUBLISHER_WORD, ABSENT, "0xae97", TX,
                json.nullNode(), mined("0x1"), PRESENT));
        var tx = client.registerReceipt(HASH).orElseThrow();
        assertEquals(new ReceiptRegistryClient.Confirmation(TX, BigInteger.TWO, BigInteger.valueOf(44695)), tx);
        assertEquals(List.of("eth_chainId", "eth_getCode", "eth_call", "eth_call", "eth_estimateGas",
                "eth_sendTransaction", "eth_getTransactionReceipt", "eth_getTransactionReceipt", "eth_call"),
                requests.stream().map(r -> r.path("method").asString()).toList());
        var send = requests.get(5).at("/params/0");
        assertEquals(REGISTRY, send.path("to").asString());
        assertEquals(ACCOUNT, send.path("from").asString());
        assertEquals("0xe1fa8e84" + HASH, send.path("data").asString());
        assertEquals("0xae97", send.path("gas").asString());
        assertEquals("0x1d1a696d" + HASH, requests.getLast().at("/params/0/data").asString());
    }

    @Test
    void existingRegistrationSkipsTransaction() throws Exception {
        replies.addAll(List.of("0x7a69", "0x6000", PUBLISHER_WORD, PRESENT));
        assertTrue(client.registerReceipt(HASH).isEmpty());
        assertEquals(4, requests.size());
    }

    @Test
    void rejectsWrongChainMissingCodeAndWrongPublisherBeforeSending() {
        replies.add("0x1");
        assertThrows(IOException.class, () -> client.registerReceipt(HASH));
        replies.addAll(List.of("0x7a69", "0x"));
        assertThrows(IOException.class, () -> client.registerReceipt(HASH));
        replies.addAll(List.of("0x7a69", "0x6000", ABSENT));
        assertThrows(IOException.class, () -> client.registerReceipt(HASH));
        assertEquals(6, requests.size());
    }

    @Test
    void rejectsRevertAndSuccessWithoutRegistration() {
        replies.addAll(List.of("0x7a69", "0x6000", PUBLISHER_WORD, ABSENT, "0xae97", TX, mined("0x0")));
        assertThrows(IOException.class, () -> client.registerReceipt(HASH));
        replies.addAll(List.of("0x7a69", "0x6000", PUBLISHER_WORD, ABSENT, "0xae97", TX, mined("0x1"), ABSENT));
        assertThrows(IOException.class, () -> client.registerReceipt(HASH));
    }

    @Test
    void distinguishesKnownPendingFromUnknownAndFailedTransactions() throws Exception {
        var pending = matchingTransaction().putNull("blockHash").putNull("blockNumber");
        replies.addAll(List.of("0x7a69", pending, json.nullNode()));
        assertEquals(PENDING, verifier.verify(reference, HASH).status());
        replies.addAll(List.of("0x7a69", json.nullNode()));
        assertEquals(ERROR, verifier.verify(reference, HASH).status());
        replies.addAll(List.of("0x7a69", matchingTransaction(), json.nullNode()));
        assertEquals(ERROR, verifier.verify(reference, HASH).status());
        replies.addAll(List.of("0x7a69", matchingTransaction(), mined("0x0")));
        assertEquals(ERROR, verifier.verify(reference, HASH).status());
    }

    @Test
    void checksTheSpecificTransactionEventCanonicalBlockAndDepth() throws Exception {
        var receipt = json.createObjectNode().put("transactionHash", TX).put("blockHash", BLOCK)
                .put("blockNumber", "0x2").put("to", REGISTRY).put("status", "0x1");
        var event = receipt.putArray("logs").addObject().put("address", REGISTRY)
                .put("transactionHash", TX).put("blockHash", BLOCK);
        event.putArray("topics").add(ReceiptRegistrationVerifier.REGISTERED_EVENT).add("0x" + HASH);
        var block = Map.of("hash", BLOCK);
        replies.addAll(List.of("0x7a69", matchingTransaction(), receipt, "0x3", block));
        assertEquals(PENDING, verifier.verify(reference, HASH).status());
        replies.addAll(List.of("0x7a69", matchingTransaction(), receipt, "0x4", block));
        assertEquals(VALID, verifier.verify(reference, HASH).status());
        replies.addAll(List.of("0x7a69", matchingTransaction(), receipt, "0x4", Map.of("hash", TX)));
        assertThrows(IOException.class, () -> verifier.verify(reference, HASH));
        event.put("address", ACCOUNT);
        replies.addAll(List.of("0x7a69", matchingTransaction(), receipt, "0x4", block));
        assertEquals(INVALID, verifier.verify(reference, HASH).status());
        replies.addAll(List.of("0x7a69", matchingTransaction().put("input", "0xe1fa8e84" + "11".repeat(32))));
        assertEquals(INVALID, verifier.verify(reference, HASH).status());
        assertEquals(INVALID, verifier.verify(new BlockchainReference(reference.chainId(), ACCOUNT, TX), HASH).status());
        assertThrows(IOException.class, () -> verifier.verify(reference, HASH)); // Node returns RPC error
    }

    private tools.jackson.databind.node.ObjectNode matchingTransaction() {
        return json.createObjectNode().put("hash", TX).put("to", REGISTRY).put("input", "0xe1fa8e84" + HASH)
                .put("blockNumber", "0x2").put("blockHash", BLOCK);
    }

    private static Map<String, String> mined(String status) {
        return Map.of("from", ACCOUNT, "to", REGISTRY, "transactionHash", TX, "status", status,
                "blockNumber", "0x2", "gasUsed", "0xae97");
    }
}
