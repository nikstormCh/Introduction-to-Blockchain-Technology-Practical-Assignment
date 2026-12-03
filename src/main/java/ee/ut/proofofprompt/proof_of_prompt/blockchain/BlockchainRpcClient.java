package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.math.BigInteger;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;

final class BlockchainRpcClient {
    private final HttpClient http;
    private final JsonMapper json;
    private final URI endpoint;

    BlockchainRpcClient(HttpClient http, JsonMapper json, URI endpoint) {
        this.http = http;
        this.json = json;
        this.endpoint = endpoint;
    }

    JsonNode rpc(String method, List<?> params) throws IOException, InterruptedException {
        var body = Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params);
        // A local Hardhat node accepts HTTP/1.1 POSTs and reserves upgrades for WebSockets.
        var request = HttpRequest.newBuilder(endpoint).version(HttpClient.Version.HTTP_1_1).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body))).build();
        HttpResponse<byte[]> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (ConnectException unavailable) {
            throw new IOException("Cannot connect to the configured blockchain RPC endpoint", unavailable);
        }
        if (response.statusCode() != 200) throw new IOException(method + " returned HTTP " + response.statusCode());
        JsonNode reply;
        try {
            reply = json.readTree(response.body());
        } catch (tools.jackson.core.JacksonException malformed) {
            throw new IOException("Invalid JSON response to " + method, malformed);
        }
        if (reply == null || !"2.0".equals(reply.path("jsonrpc").asString(""))
                || !reply.path("id").isIntegralNumber() || !BigInteger.ONE.equals(reply.path("id").bigIntegerValue())) {
            throw new IOException("Invalid JSON-RPC response to " + method);
        }
        if (reply.has("error")) throw new IOException(method + ": " + reply.path("error").path("message").asString("RPC error"));
        if (!reply.has("result")) throw new IOException("Missing JSON-RPC result for " + method);
        return reply.get("result");
    }

    static BigInteger quantity(JsonNode value) throws IOException {
        String hex = value.asString("");
        if (!hex.matches("0x(?:0|[1-9a-fA-F][0-9a-fA-F]*)")) throw new IOException("Invalid JSON-RPC quantity");
        return new BigInteger(hex.substring(2), 16);
    }

}
