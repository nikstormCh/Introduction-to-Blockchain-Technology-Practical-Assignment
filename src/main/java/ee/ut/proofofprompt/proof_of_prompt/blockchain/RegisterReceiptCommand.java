package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import ee.ut.proofofprompt.proof_of_prompt.ProofOfPromptApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

public final class RegisterReceiptCommand {
    private RegisterReceiptCommand() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected one acceptedRequestId (UUID)");
        UUID requestId = UUID.fromString(args[0]);
        try (var app = new SpringApplicationBuilder(ProofOfPromptApplication.class).web(WebApplicationType.NONE).run();
             var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            var settings = app.getEnvironment();
            var rpc = URI.create(settings.getProperty("PROOF_BLOCKCHAIN_RPC_URL", "http://127.0.0.1:8545"));
            var chainId = new BigInteger(settings.getProperty("PROOF_BLOCKCHAIN_CHAIN_ID", "31337"));
            var registry = settings.getRequiredProperty("PROOF_BLOCKCHAIN_REGISTRY_ADDRESS");
            var publisher = settings.getRequiredProperty("PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS");
            var client = new ReceiptRegistryClient(http, app.getBean(JsonMapper.class), rpc, chainId, registry, publisher);
            var registration = app.getBean(ReceiptRegistrationService.class).registerReceipt(requestId, client);
            String transactionHash = registration.reference().transactionHash();
            System.out.printf("chainId=%s registry=%s receiptHash=0x%s transactionHash=%s%n",
                    chainId, registry, registration.receiptHash(), transactionHash);
            if (!registration.submitted()) System.out.println("Using existing registration reference");
            var confirmation = client.confirmRegistration(transactionHash, registration.receiptHash());
            System.out.printf("blockNumber=%s gasUsed=%s%n", confirmation.blockNumber(), confirmation.gasUsed());
        }
    }
}
