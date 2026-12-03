package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.web.VerificationController;
import ee.ut.proofofprompt.proof_of_prompt.web.WebErrorHandler;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;

/** Independent web verifier with explicit imports and no persistence component scan. */
public final class InvestigatorApplication {
    private InvestigatorApplication() {}

    public static void main(String[] args) {
        new SpringApplicationBuilder(InvestigatorConfiguration.class).profiles("investigator").run(args);
    }

    @Configuration(proxyBeanMethods = false)
    @Profile("investigator")
    @EnableAutoConfiguration(excludeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
    @Import({VerificationController.class, WebErrorHandler.class})
    public static class InvestigatorConfiguration {}
}
