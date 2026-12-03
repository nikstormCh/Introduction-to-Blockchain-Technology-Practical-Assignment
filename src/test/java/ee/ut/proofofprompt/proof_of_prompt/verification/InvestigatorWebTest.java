package ee.ut.proofofprompt.proof_of_prompt.verification;

import ee.ut.proofofprompt.proof_of_prompt.crypto.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.*;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InvestigatorWebTest {
    @Test
    void servesVerifierAndChecksSignedPackagesWithoutDatabaseBeans() throws Exception {
        try (var app = new SpringApplicationBuilder(InvestigatorApplication.InvestigatorConfiguration.class)
                .profiles("investigator").properties(Map.of("server.port", "0")).run("--server.port=0");
             var http = HttpClient.newHttpClient()) {
            assertTrue(app.getBeansOfType(javax.sql.DataSource.class).isEmpty());
            assertTrue(app.getBeansOfType(JdbcTemplate.class).isEmpty());
            var web = (org.springframework.boot.web.server.context.WebServerApplicationContext) app;
            String base = "http://127.0.0.1:" + web.getWebServer().getPort();
            var page = http.send(HttpRequest.newBuilder(URI.create(base + "/")).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, page.statusCode());
            assertTrue(page.body().contains("verification-form"));
            var settings = http.send(HttpRequest.newBuilder(URI.create(base + "/api/interface")).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertTrue(settings.body().contains("\"operator\":false"));

            var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            var request = new CommitmentService().commit(List.of(new InputMessage(MessageRole.USER, "Selected")));
            var receipt = new RequestAcceptanceReceiptIssuer(keys.getPrivate(), "test", Clock.systemUTC()).issueSignedReceipt(request, "test");
            String evidence = DisclosurePackageJson.write(new DisclosurePackage(request.disclose(0), receipt, Optional.empty()));
            String boundary = "step7-test-boundary";
            var bytes = new java.io.ByteArrayOutputStream();
            writePart(bytes, boundary, "package", "evidence.json", evidence.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            writePart(bytes, boundary, "certificate", "public.der", keys.getPublic().getEncoded());
            bytes.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"expectedRequestId\"\r\n\r\n"
                    + request.acceptedRequestId() + "\r\n--" + boundary + "--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var response = http.send(HttpRequest.newBuilder(URI.create(base + "/api/verifications"))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(bytes.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("\"status\":\"ERROR\""));
            assertTrue(response.body().contains("No blockchain reference"));
            assertEquals(404, http.send(HttpRequest.newBuilder(URI.create(base + "/api/requests/" + request.acceptedRequestId()))
                    .GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        }
    }

    private static void writePart(java.io.ByteArrayOutputStream output, String boundary, String name, String file, byte[] bytes)
            throws Exception {
        output.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + file
                + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        output.write(bytes);
        output.write("\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
