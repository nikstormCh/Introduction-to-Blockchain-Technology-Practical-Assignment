package ee.ut.proofofprompt.proof_of_prompt.workflow;

import com.sun.net.httpserver.HttpServer;
import ee.ut.proofofprompt.proof_of_prompt.ProofOfPromptApplication;
import ee.ut.proofofprompt.proof_of_prompt.blockchain.*;
import ee.ut.proofofprompt.proof_of_prompt.crypto.RequestAcceptanceReceiptIssuer;
import ee.ut.proofofprompt.proof_of_prompt.persistence.AcceptedRequestEvidenceRepository;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Qualifier;
import tools.jackson.databind.json.JsonMapper;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.ExecutorService;
import static org.mockito.Mockito.*;

/** The live demo uses the production workflow. A test profile supplies the loopback model. */
@Configuration(proxyBeanMethods = false)
@Profile("step8-observed")
public class StepEightOperator {
    public static void main(String[] args) {
        var application = new SpringApplicationBuilder(ProofOfPromptApplication.class, StepEightOperator.class)
                .profiles("model-request", "step8-observed");
        if ("controlled".equals(System.getenv("PROOF_STEP8_PROVIDER"))) application.profiles("step8-controlled");
        application.run(args);
    }

    @Bean
    @Primary
    HttpClient measuredHttp(@Qualifier("groqHttpTransport") HttpClient transport) throws Exception {
        var observed = mock(HttpClient.class, withSettings().stubOnly());
        doAnswer(call -> {
            HttpRequest request = call.getArgument(0);
            HttpResponse.BodyHandler<Object> handler = call.getArgument(1);
            long start = System.nanoTime();
            var response = transport.send(request, handler);
            long elapsed = System.nanoTime() - start;
            if (request.uri().getPath().endsWith("/chat/completions") || request.uri().getPath().equals("/chat")) {
                var file = Path.of(System.getenv("PROOF_STEP8_OUTPUT"), "model-http-ns.txt");
                Files.writeString(file, Long.toString(elapsed), StandardOpenOption.CREATE_NEW);
            }
            return response;
        }).when(observed).send(any(), any());
        return observed;
    }

    @Bean(destroyMethod = "stop")
    @Profile("step8-controlled")
    LocalModel localModel() throws Exception {
        return new LocalModel();
    }

    static class LocalModel {
        private final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        LocalModel() throws Exception {
            server.createContext("/chat", exchange -> {
                try (exchange) {
                    exchange.getRequestBody().readAllBytes();
                    byte[] body = """
                            {"choices":[{"message":{"role":"assistant","content":"Controlled local response"}}]}
                            """.getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            server.start();
        }
        public void stop() { server.stop(0); }
    }

    @Bean
    @Primary
    @Profile("step8-controlled")
    RequestProcessingService controlledWorkflow(RequestAcceptanceReceiptIssuer issuer, AcceptedRequestEvidenceRepository evidence,
            ModelExecutionRepository executions, ReceiptRegistrationService registration, ReceiptRegistryClient registry,
            ExecutorService externalCalls, LocalModel local, HttpClient http, JsonMapper json) {
        var endpoint = URI.create("http://127.0.0.1:" + local.server.getAddress().getPort() + "/chat");
        return new RequestProcessingService(issuer, evidence, new GroqChatClient(http, endpoint, "fixture", json),
                executions, "local-web-fixture", registration, registry, externalCalls);
    }
}
