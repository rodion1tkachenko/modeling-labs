package ru.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.studio.model.Job;
import ru.studio.model.SimulationConfig;
import ru.studio.model.StudioSnapshot;
import ru.studio.service.CsvExporter;
import ru.studio.service.SimulationService;
import ru.studio.web.ParameterCatalog;
import ru.studio.web.dto.ExperimentDto;

import static org.junit.jupiter.api.Assertions.*;

/** Эталоны сняты с develop до рефакторинга. Сравнение выполняется по каждому такту. */
class BehaviorRegressionTest {
    private final ObjectMapper json = new ObjectMapper();

    @ParameterizedTest
    @ValueSource(strings = {"default", "interval14", "zero-defects", "all-defects", "fractional",
        "many-crews", "threshold12", "threshold13", "shooting-threshold12", "shooting-threshold13", "zero-threshold", "half-hour"})
    void matchesEveryLegacyFrameAndCsvByte(String scenario) throws Exception {
        JsonNode legacy = json.readTree(readFixture(scenario + ".json.gz"));
        Map<String, String> input = new LinkedHashMap<>();
        legacy.get("config").fields().forEachRemaining(e -> input.put(e.getKey(), e.getValue().asText()));
        var result = new SimulationService().run(ParameterCatalog.parse(input));
        JsonNode expectedFrames = legacy.get("frames");
        assertEquals(expectedFrames.size(), result.frames().size());
        for (int i = 0; i < expectedFrames.size(); i++) {
            StudioSnapshot frame = result.frames().get(i);
            assertEquals(expectedFrames.get(i), legacyView(frame), scenario + ", такт " + i);
            long occupied = frame.preparationCrews().stream().filter(c -> c.job() != null).count()
                + frame.shootingCrews().stream().filter(c -> c.job() != null).count();
            assertEquals(frame.statistics().arrived(), frame.statistics().completed()
                + frame.preparationQueue().size() + frame.shootingQueue().size() + occupied);
        }
        assertArrayEquals(readFixture(scenario + ".csv.gz"),
            new CsvExporter().export(result).getBytes(StandardCharsets.UTF_8), scenario + " CSV");
        JsonNode wire = json.valueToTree(ExperimentDto.from(result));
        assertEquals(expectedFrames.size(), wire.get("frames").size());
        assertTrue(wire.get("frames").get(0).get("prep").get(0).has("remainingHours"));
    }

    @Test
    void thresholdFixturesExerciseDifferentDecisions() throws Exception {
        assertFalse(java.util.Arrays.equals(readFixture("threshold12.csv.gz"), readFixture("threshold13.csv.gz")));
        assertFalse(java.util.Arrays.equals(readFixture("shooting-threshold12.csv.gz"),
            readFixture("shooting-threshold13.csv.gz")));
    }

    private byte[] readFixture(String name) throws Exception {
        try (InputStream raw = getClass().getResourceAsStream("/baselines/" + name)) {
            assertNotNull(raw, name);
            try (var gzip = new GZIPInputStream(raw)) { return gzip.readAllBytes(); }
        }
    }

    /** Адаптация к старому представлению нужна только для сравнения эталонов. */
    private JsonNode legacyView(StudioSnapshot frame) {
        var stats = frame.statistics();
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("time", SimulationConfig.hours(frame.tick()));
        view.put("q1", frame.preparationQueue().stream().map(this::legacyJob).toList());
        view.put("q2", frame.shootingQueue().stream().map(this::legacyJob).toList());
        view.put("prep", legacyCrews(frame.preparationCrews()));
        view.put("film", legacyCrews(frame.shootingCrews()));
        view.put("arrived", stats.arrived());
        view.put("ready", stats.completed());
        view.put("faults", stats.defects());
        view.put("temp", stats.temporaryShare());
        view.put("fast", stats.acceleratedShare());
        view.put("wait", stats.averageWaitingHours());
        view.put("events", frame.events());
        view.put("moves", frame.transitions().stream().map(m -> List.of(m.job(), m.from(), m.to())).toList());
        return json.valueToTree(view);
    }

    private String legacyJob(Job job) {
        return job.description() + (job.repair() ? " · исправление" : "");
    }

    private List<List<Object>> legacyCrews(List<StudioSnapshot.CrewState> crews) {
        return crews.stream().map(c -> List.<Object>of(c.name(),
            c.job() == null ? "" : "№" + c.job().id() + " · " + c.operation().label(),
            SimulationConfig.hours(c.remainingTicks()))).toList();
    }
}
