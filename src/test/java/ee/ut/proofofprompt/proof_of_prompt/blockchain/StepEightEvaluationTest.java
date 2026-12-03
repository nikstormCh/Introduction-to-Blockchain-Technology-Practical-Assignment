package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import ee.ut.proofofprompt.proof_of_prompt.persistence.*;
import ee.ut.proofofprompt.proof_of_prompt.verification.*;
import ee.ut.proofofprompt.proof_of_prompt.workflow.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.BufferedWriter;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static ee.ut.proofofprompt.proof_of_prompt.verification.VerificationResult.Status.*;
import static java.lang.System.nanoTime;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "PROOF_STEP8_MEASURE", matches = "true")
@EnabledIfEnvironmentVariable(named = "PROOF_RESTART_PHASE", matches = "write")
class StepEightEvaluationTest {
    private static final String MODEL = "controlled-10ms";
    @Autowired JdbcTemplate db;
    @Autowired AcceptedRequestEvidenceRepository evidence;
    @Autowired ModelExecutionRepository executions;
    @Autowired ReceiptRegistrationService registration;
    @Autowired JsonMapper json;

    private final KeyPair signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    private final CommitmentService commitments = new CommitmentService();
    private final RequestAcceptanceReceiptIssuer issuer = new RequestAcceptanceReceiptIssuer(signer.getPrivate(),
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(signer.getPublic().getEncoded())), Clock.systemUTC());
    private final DisclosurePackageVerifier verifier = new DisclosurePackageVerifier();
    private enum Mode { LOG, SIGNED, CHAIN }
    private record Trial(int messages, int messageBytes, int repetition, Mode mode) {}
    private record ModelTiming(long callNs, long branchNs) {}
    private record Submission(BlockchainReference ref, long started, long returned) {}
    private ReceiptRegistryClient registry;
    private ReceiptRegistrationVerifier chain;
    private BlockchainRpcClient node;
    private String otherTransaction;
    private BufferedWriter requests, packages, checks;

    StepEightEvaluationTest() throws GeneralSecurityException {}

    @Test
    void measureAndCheckEvidence() throws Exception {
        Path output = Path.of(System.getenv("PROOF_STEP8_OUTPUT"));
        URI rpc = URI.create(System.getenv("PROOF_BLOCKCHAIN_RPC_URL"));
        assertTrue(rpc.getHost().equals("127.0.0.1"));
        assertEquals("31337", System.getenv("PROOF_BLOCKCHAIN_CHAIN_ID"));
        assertEquals("proof_of_prompt_test", db.queryForObject("SELECT current_database()", String.class));
        String address = System.getenv("PROOF_BLOCKCHAIN_REGISTRY_ADDRESS");
        var chainId = BigInteger.valueOf(31337);
        try (var http = HttpClient.newHttpClient(); var workers = Executors.newVirtualThreadPerTaskExecutor();
             var requestFile = writer(output, "requests"); var packageFile = writer(output, "disclosures");
             var checkFile = writer(output, "checks")) {
            requests = requestFile;
            packages = packageFile;
            checks = checkFile;
            registry = new ReceiptRegistryClient(http, json, rpc, chainId, address, System.getenv("PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS"));
            chain = new ReceiptRegistrationVerifier(http, rpc, chainId, address, 1);
            node = new BlockchainRpcClient(http, json, rpc);
            for (int count : List.of(1, 3, 8, 32, 128)) {
                for (int size : List.of(256, 1024, 4096)) {
                    var input = inputMessages(count, size);
                    for (int rep = -5; rep < 30; rep++) {
                        for (int offset = 0; offset < Mode.values().length; offset++) {
                            var mode = Mode.values()[Math.floorMod(rep + offset, 3)];
                            measure(new Trial(count, size, rep, mode), input, workers);
                        }
                    }
                    requests.flush();
                    packages.flush();
                    checks.flush();
                }
            }
        }
    }

    private static BufferedWriter writer(Path output, String name) throws Exception {
        return Files.newBufferedWriter(output.resolve(name + ".jsonl"), StandardOpenOption.CREATE_NEW);
    }

    private static List<InputMessage> inputMessages(int count, int size) {
        Random random = new Random(20261202L + 8192L * count + size);
        var input = new ArrayList<InputMessage>();
        for (int i = 0; i < count; i++) {
            var text = new StringBuilder(size);
            while (text.length() < size) text.append((char) ('a' + random.nextInt(26)));
            input.add(new InputMessage(i == 0 && count > 1 ? MessageRole.SYSTEM : MessageRole.USER, text.toString()));
        }
        return List.copyOf(input);
    }

    private void measure(Trial trial, List<InputMessage> input, ExecutorService workers) throws Exception {
        var row = (ObjectNode) json.valueToTree(trial);
        long start = nanoTime();
        UUID id;
        SignedRequestAcceptanceReceipt signed = null;
        if (trial.mode == Mode.LOG) {
            id = UUID.randomUUID();
            db.update("INSERT INTO step8_local_log (id, messages) VALUES (?, ?)", id, json.writeValueAsBytes(input));
        } else {
            var committed = commitments.commit(input);
            long committedAt = nanoTime();
            signed = issuer.issueSignedReceipt(committed, MODEL);
            long signedAt = nanoTime();
            evidence.saveAcceptedRequestEvidence(new AcceptedRequestEvidence(committed, signed));
            long savedAt = nanoTime();
            row.put("commitTreeNs", committedAt - start).put("signNs", signedAt - committedAt).put("evidenceStoreNs", savedAt - signedAt);
            id = committed.acceptedRequestId();
        }
        long accepted = nanoTime();
        var model = workers.submit(() -> recordModel(id, trial.mode));
        CompletableFuture<Submission> submission = trial.mode == Mode.CHAIN
                ? CompletableFuture.supplyAsync(() -> submit(id), workers) : null;
        var receiptForObserver = signed;
        var observation = submission == null ? null : submission.thenApplyAsync(sent -> {
            try {
                return observe(sent, receiptForObserver);
            } catch (Exception failure) {
                throw new CompletionException(failure);
            }
        }, workers);
        var modelTiming = model.get();
        var sent = submission == null ? null : submission.get();
        long returned = nanoTime();
        row.put("id", id.toString()).put("acceptNs", accepted - start).put("modelNs", modelTiming.callNs)
                .put("modelBranchNs", modelTiming.branchNs).put("requestNs", returned - start);
        if (observation != null) row.setAll(observation.get());
        append(requests, row);
        if (signed != null) {
            var stored = evidence.findAcceptedRequestEvidence(id).orElseThrow();
            for (int position : IntStream.of(0, trial.messages / 2, trial.messages - 1).distinct().toArray()) {
                measurePackage(trial, stored, position, sent);
            }
        }
        if (sent != null) otherTransaction = sent.ref.transactionHash();
    }

    private ModelTiming recordModel(UUID id, Mode mode) throws InterruptedException {
        long start = nanoTime();
        Thread.sleep(Duration.ofMillis(10));
        var answer = ModelExecutionOutcome.succeeded("Controlled answer");
        long responded = nanoTime();
        if (mode == Mode.LOG) {
            assertEquals(1, db.update("UPDATE step8_local_log SET response = ? WHERE id = ?", answer.modelResponse(), id));
        } else {
            executions.recordFinalOutcome(id, answer);
        }
        return new ModelTiming(responded - start, nanoTime() - start);
    }

    private Submission submit(UUID id) {
        long start = nanoTime();
        var result = registration.submitReceipt(id, registry);
        long returned = nanoTime();
        assertEquals(BlockchainSubmissionOutcome.Status.SUBMITTED, result.submissionStatus(), result.explanation());
        assertTrue(result.outcomeSaved());
        return new Submission(result.reference(), start, returned);
    }

    private ObjectNode observe(Submission sent, SignedRequestAcceptanceReceipt signed) throws Exception {
        var receipt = node.rpc("eth_getTransactionReceipt", List.of(sent.ref.transactionHash()));
        long included = nanoTime();
        assertEquals("0x1", receipt.required("status").asString());
        var result = chain.verify(sent.ref, SignedReceiptHasher.computeSignedReceiptHash(signed));
        long confirmed = nanoTime();
        assertEquals(VALID, result.status());
        var gas = BlockchainRpcClient.quantity(receipt.required("gasUsed"));
        var price = BlockchainRpcClient.quantity(receipt.required("effectiveGasPrice"));
        return json.createObjectNode().put("submissionNs", sent.returned - sent.started)
                .put("inclusionObservedNs", included - sent.started).put("confirmationObservedNs", confirmed - sent.started)
                .put("gasUsed", gas).put("effectiveGasPriceWei", price).put("feeWei", gas.multiply(price))
                .put("tx", sent.ref.transactionHash()).put("block", BlockchainRpcClient.quantity(receipt.required("blockNumber")));
    }

    private void measurePackage(Trial trial, AcceptedRequestEvidence stored, int pos, Submission sent) throws Exception {
        var request = stored.committedRequest();
        var ref = sent == null ? Optional.<BlockchainReference>empty() : Optional.of(sent.ref);
        var selected = request.disclose(pos);
        String encoded = DisclosurePackageJson.write(new DisclosurePackage(selected, stored.signedReceipt(), ref));
        long start = nanoTime();
        var parsed = DisclosurePackageJson.read(encoded);
        var body = parsed.signedReceipt().receiptBody();
        var disclosure = parsed.disclosure();
        boolean local = ReceiptSignatureVerifier.verifyReceiptSignature(parsed.signedReceipt(), signer.getPublic())
                && body.recordsAcceptanceOf(request.acceptedRequestId())
                && MerkleTree.verify(disclosure.message(), disclosure.proof(), body.requestMessagesMerkleRoot(), body.messageCountInRequest());
        long localNs = nanoTime() - start;
        assertTrue(local);
        var row = (ObjectNode) json.valueToTree(trial);
        row.put("id", request.acceptedRequestId().toString()).put("position", pos)
                .put("packageBytes", encoded.getBytes(StandardCharsets.UTF_8).length)
                .put("siblings", selected.proof().steps().size()).put("proofJsonBytes", json.writeValueAsBytes(selected.proof()).length)
                .put("localNs", localNs);
        if (sent != null) {
            start = nanoTime();
            var result = verifier.verify(encoded, request.acceptedRequestId(), signer.getPublic(), chain::verify);
            row.put("verifyNs", nanoTime() - start).put("status", result.status().name());
            assertEquals(VALID, result.status(), result.explanation());
            if (trial.repetition == 0) {
                for (var message : request.messages()) {
                    if (message.position() != pos) {
                        assertFalse(encoded.contains(message.content()));
                        assertFalse(encoded.contains(message.randomValue()));
                    }
                }
                checkMutations(encoded, request.acceptedRequestId(), row);
            }
        }
        append(packages, row);
    }

    private void checkMutations(String encoded, UUID id, ObjectNode trial) throws Exception {
        var original = (ObjectNode) json.readTree(encoded);
        var names = new ArrayList<>(List.of("content", "role", "position", "randomValue", "signature", "expectedId",
                "otherTransaction", "missingReference", "unknownTransaction"));
        if (!original.at("/proof/steps").isEmpty()) names.add("proof");
        for (String name : names) {
            var altered = original.deepCopy();
            var message = (ObjectNode) altered.required("message");
            var reference = (ObjectNode) altered.required("blockchainReference");
            UUID expectedId = id;
            var expected = INVALID;
            switch (name) {
                case "content" -> message.put("content", message.required("content").asString() + "!");
                case "role" -> message.put("role", "ASSISTANT");
                case "position" -> message.put("position", message.required("position").asInt() + 1);
                case "randomValue" -> message.put("randomValue", differentHex(message.required("randomValue").asString()));
                case "signature" -> {
                    var receipt = (ObjectNode) altered.required("signedReceipt");
                    byte[] signature = Base64.getDecoder().decode(receipt.required("receiptSignatureBase64").asString());
                    // Change the low bits of S while preserving the Ed25519 signature encoding.
                    signature[32] ^= 1;
                    receipt.put("receiptSignatureBase64", Base64.getEncoder().encodeToString(signature));
                }
                case "proof" -> {
                    var step = (ObjectNode) altered.at("/proof/steps/0");
                    step.put("hash", differentHex(step.required("hash").asString()));
                }
                case "expectedId" -> expectedId = UUID.randomUUID();
                case "otherTransaction" -> reference.put("transactionHash", Objects.requireNonNull(otherTransaction));
                case "missingReference" -> { altered.remove("blockchainReference"); expected = ERROR; }
                case "unknownTransaction" -> { reference.put("transactionHash", "0x" + "00".repeat(32)); expected = ERROR; }
                default -> throw new IllegalStateException(name);
            }
            var result = verifier.verify(json.writeValueAsString(altered), expectedId, signer.getPublic(), chain::verify);
            var row = json.createObjectNode().put("case", name).put("expected", expected.name()).put("actual", result.status().name())
                    .put("id", id.toString()).put("position", trial.required("position").asInt())
                    .put("messages", trial.required("messages").asInt()).put("messageBytes", trial.required("messageBytes").asInt())
                    .put("explanation", result.explanation());
            append(checks, row);
            assertEquals(expected, result.status(), row.toString());
        }
    }

    private static String differentHex(String value) {
        return (value.startsWith("0") ? "1" : "0") + value.substring(1);
    }

    private void append(BufferedWriter writer, ObjectNode row) throws Exception {
        writer.write(json.writeValueAsString(row));
        writer.newLine();
    }
}
