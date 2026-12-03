package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.ProofOfPromptApplication;
import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidenceRepository;
import ee.ut.proofofprompt.proof_of_prompt.persistence.BlockchainReferenceRepository;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

public final class ExportDisclosureCommand {
    private ExportDisclosureCommand() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected acceptedRequestId, message position and new output file");
        UUID requestId = UUID.fromString(args[0]);
        int position = Integer.parseInt(args[1]);
        try (var app = new SpringApplicationBuilder(ProofOfPromptApplication.class).web(WebApplicationType.NONE).run()) {
            var evidence = app.getBean(AcceptedRequestEvidenceRepository.class).findAcceptedRequestEvidence(requestId)
                    .orElseThrow(() -> new IllegalArgumentException("No stored evidence for the selected request"));
            if (position < 0 || position >= evidence.committedRequest().messageCount())
                throw new IllegalArgumentException("No stored message at the selected position");
            var reference = app.getBean(BlockchainReferenceRepository.class).findReference(requestId);
            var disclosure = new DisclosurePackage(evidence.committedRequest().disclose(position), evidence.signedReceipt(), reference);
            Files.writeString(Path.of(args[2]), DisclosurePackageJson.write(disclosure), StandardOpenOption.CREATE_NEW);
        }
    }
}
