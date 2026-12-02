package ru.studio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.studio.service.SimulationService;
import ru.studio.web.ParameterCatalog;
import ru.studio.web.SimulationController;

import static org.junit.jupiter.api.Assertions.*;

class HttpContractTest {
    private static HttpServer server;
    private static String base;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    @BeforeAll
    static void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        new SimulationController(new SimulationService()).register(server);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() { if (server != null) server.stop(0); }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(),
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Test
    void servesModulesAndPageFromClasspath() throws Exception {
        assertTrue(get("/").body().contains("type=\"module\""));
        for (String module : new String[]{"app.js", "diagram.js", "parameters.js", "playback.js", "dom.js", "generators.js"}) {
            var response = get("/" + module);
            assertEquals(200, response.statusCode());
            assertTrue(response.headers().firstValue("Content-Type").orElseThrow().contains("text/javascript"));
        }
        assertEquals(404, get("/unknown.js").statusCode());
        assertEquals(17, json.readTree(get("/api/parameters").body()).size());
    }

    @Test
    void supportsSeededRunDiagnosticsAndCsvWithMatchingParameters() throws Exception {
        String query = "?seed=42&duration=20.5";
        var response = get("/api/run" + query);
        assertEquals(200, response.statusCode());
        var result = json.readTree(response.body());
        assertEquals(42, result.get("seed").asInt());
        assertEquals(42, result.get("frames").size());
        assertEquals(response.body(), get("/api/run" + query).body());
        assertFalse(json.readTree(get("/api/run").body()).has("seed"));

        var csv = get("/protocol.csv" + query);
        assertEquals(200, csv.statusCode());
        assertEquals(43, csv.body().lines().count());
        assertTrue(csv.body().lines().skip(1).allMatch(line -> line.endsWith(";42")));

        var diagnostics = get("/api/generators?seed=42");
        assertEquals(200, diagnostics.statusCode());
        assertEquals(9, json.readTree(diagnostics.body()).get("checks").size());
        assertEquals(400, get("/api/generators").statusCode());
        assertEquals(400, get("/api/run?seed=2147483648").statusCode());
    }

    @Test
    void sendsTypedSnapshotAndExportsSameAppliedConfiguration() throws Exception {
        var values = ParameterCatalog.defaultValues();
        values.put("t12", "14");
        values.put("n11", "7");
        values.put("n21", "12");
        values.put("duration", "80.5");
        String query = values.entrySet().stream().map(e ->
            URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)
        ).collect(Collectors.joining("&"));
        var response = get("/api/run?" + query);
        assertEquals(200, response.statusCode());
        var result = json.readTree(response.body());
        var frames = result.get("frames");
        assertEquals(162, frames.size());
        assertEquals(80.5, frames.get(161).get("time").asDouble());
        assertEquals(8, frames.get(0).get("prep").size());
        assertEquals(12, frames.get(0).get("film").size());
        assertTrue(frames.get(28).get("prep").get(1).get("job").has("category"));
        assertTrue(frames.get(28).get("moves").get(0).has("from"));

        var csv = get("/protocol.csv?" + query);
        assertEquals(200, csv.statusCode());
        assertTrue(csv.body().startsWith("\uFEFF"));
        assertEquals(163, csv.body().lines().count());
        assertEquals(200, get("/api/run").statusCode());
    }

    @Test
    void preservesValidationAndMethodErrors() throws Exception {
        var response = get("/api/run?t2=0.25");
        assertEquals(400, response.statusCode());
        assertTrue(json.readTree(response.body()).get("errors").has("t2"));
        var post = client.send(HttpRequest.newBuilder(URI.create(base + "/api/run"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.ofString());
        assertEquals(405, post.statusCode());
        assertEquals("GET", post.headers().firstValue("Allow").orElseThrow());
    }
}
