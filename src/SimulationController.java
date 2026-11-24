import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** HTTP-маршруты страницы и расчёта. Каждый запрос задаёт собственный эксперимент. */
final class SimulationController {
    private final SimulationService service;

    SimulationController(SimulationService service) {
        this.service = service;
    }

    void register(HttpServer server) {
        server.createContext("/api/parameters", x -> {
            if (acceptGet(x)) send(x, 200, "application/json", Protocol.parameters());
        });
        server.createContext("/api/run", x -> experiment(x, false));
        server.createContext("/protocol.csv", x -> experiment(x, true));
        server.createContext("/", this::page);
    }

    private void experiment(HttpExchange x, boolean csv) throws IOException {
        if (!acceptGet(x)) return;
        try {
            SimulationConfig config = parseConfig(x.getRequestURI().getRawQuery());
            SimulationService.Result result = service.run(config);
            if (csv) x.getResponseHeaders().set("Content-Disposition", "attachment; filename=protocol.csv");
            send(x, 200, csv ? "text/csv" : "application/json", csv ? result.csv() : result.json());
        } catch (SimulationConfig.Invalid e) {
            send(x, 400, "application/json", Protocol.errors(e.errors));
        } catch (IllegalArgumentException e) {
            send(x, 400, "application/json", "{\"error\":\"Некорректные параметры запроса\"}");
        }
    }

    static SimulationConfig parseConfig(String query) {
        if (query == null || query.isEmpty()) return SimulationConfig.defaults();
        Map<String, String> values = new LinkedHashMap<>();
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 2 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
            values.put(key, value);
        }
        return new SimulationConfig(values);
    }

    private void page(HttpExchange x) throws IOException {
        if (!acceptGet(x)) return;
        String path = x.getRequestURI().getPath();
        String type = switch (path) {
            case "/" -> "text/html";
            case "/app.js" -> "text/javascript";
            case "/style.css" -> "text/css";
            default -> null;
        };
        if (type == null) {
            send(x, 404, "text/plain", "Страница не найдена");
            return;
        }
        Path file = Path.of("web", path.equals("/") ? "index.html" : path.substring(1));
        send(x, 200, type, Files.readString(file));
    }

    private boolean acceptGet(HttpExchange x) throws IOException {
        if (x.getRequestMethod().equals("GET")) return true;
        x.getResponseHeaders().set("Allow", "GET");
        send(x, 405, "text/plain", "Поддерживается GET");
        return false;
    }

    private void send(HttpExchange x, int status, String type, String text) throws IOException {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(status, data.length);
        try (var out = x.getResponseBody()) {
            out.write(data);
        }
    }
}
