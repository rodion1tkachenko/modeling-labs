package ru.studio.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.ObjectMapper;
import ru.studio.model.SimulationConfig;
import ru.studio.service.SimulationService;
import ru.studio.service.CsvExporter;
import ru.studio.web.dto.ExperimentDto;
import java.util.LinkedHashMap;
import java.util.Map;

/** HTTP-маршруты страницы и расчёта. Каждый запрос задаёт собственный эксперимент. */
public final class SimulationController {
    private final SimulationService service;
    private final ObjectMapper json = new ObjectMapper();
    private final CsvExporter csvExporter = new CsvExporter();

    public SimulationController(SimulationService service) {
        this.service = service;
    }

    public void register(HttpServer server) {
        server.createContext("/api/parameters", x -> {
            if (acceptGet(x)) send(x, 200, "application/json", json.writeValueAsString(ParameterCatalog.PARAMETERS));
        });
        server.createContext("/api/run", x -> experiment(x, false));
        server.createContext("/protocol.csv", x -> experiment(x, true));
        server.createContext("/", this::page);
    }

    /**
     * Проверяет конфигурацию запроса, запускает независимый эксперимент и возвращает JSON или CSV.
     * Ошибки полей формы возвращаются с кодом 400 и ключами параметров.
     */
    private void experiment(HttpExchange x, boolean csv) throws IOException {
        if (!acceptGet(x)) return;
        try {
            SimulationConfig config = parseConfig(x.getRequestURI().getRawQuery());
            SimulationService.Result result = service.run(config);
            if (csv) x.getResponseHeaders().set("Content-Disposition", "attachment; filename=protocol.csv");
            send(x, 200, csv ? "text/csv" : "application/json", csv ? csvExporter.export(result) : json.writeValueAsString(ExperimentDto.from(result)));
        } catch (ParameterCatalog.Invalid e) {
            send(x, 400, "application/json", json.writeValueAsString(Map.of("errors", e.errors())));
        } catch (IllegalArgumentException e) {
            send(x, 400, "application/json", "{\"error\":\"Некорректные параметры запроса\"}");
        }
    }

    /** Декодирует прежний набор query-параметров; пустой запрос означает вариант 30. */
    static SimulationConfig parseConfig(String query) {
        if (query == null || query.isEmpty()) return ParameterCatalog.parse(ParameterCatalog.defaultValues());
        Map<String, String> values = new LinkedHashMap<>();
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 2 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
            values.put(key, value);
        }
        return ParameterCatalog.parse(values);
    }

    private void page(HttpExchange x) throws IOException {
        if (!acceptGet(x)) return;
        String path = x.getRequestURI().getPath();
        String type = switch (path) {
            case "/" -> "text/html";
            case "/app.js", "/diagram.js", "/parameters.js", "/playback.js", "/dom.js" -> "text/javascript";
            case "/style.css" -> "text/css";
            default -> null;
        };
        if (type == null) {
            send(x, 404, "text/plain", "Страница не найдена");
            return;
        }
        String resource = "/static/" + (path.equals("/") ? "index.html" : path.substring(1));
        try (var stream = SimulationController.class.getResourceAsStream(resource)) {
            if (stream == null) {
                send(x, 404, "text/plain", "Страница не найдена");
                return;
            }
            send(x, 200, type, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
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
