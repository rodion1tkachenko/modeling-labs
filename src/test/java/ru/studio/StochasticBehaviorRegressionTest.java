package ru.studio;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.studio.model.Studio;
import ru.studio.service.CsvExporter;
import ru.studio.service.SimulationService;
import ru.studio.web.ParameterCatalog;

import static org.junit.jupiter.api.Assertions.*;

class StochasticBehaviorRegressionTest {
    @Test
    void calendarPreservesEveryFrameAndCsvFromTheFixedStepImplementation() throws Exception {
        // Эталоны сняты на fc582f4 до перехода на календарь событий.
        compareWithBaseline(42, Map.of(),
            "028fb9e5b07061a9ed20976331d357b71eb42b9f9bb47948fb3ec341806127a0",
            "5ce464deb13365c8412cbf763e4768766ec60cf468e91318bea926f83dfe1b1f");
        compareWithBaseline(93, Map.of(),
            "1d849650a621b7c062839e8704803b9ba5352e81216aaaecc8500e8524a7e771",
            "06db9fd7010f3d0f8a2aa4bffeb625cdbea7b5d69e38eb231cb13de164096998");
        compareWithBaseline(-7, Map.of("n11", "1", "n12", "0", "n21", "1", "n22", "0",
                "pr1", "100", "t4", "1.5", "t5", "2.5"),
            "d738abf1542bde551cdf0d3cb9dc28c67b4dfe04deba966d6d4fc6752be64f5f",
            "1904b76ddb921e931b704d3c643c8a441c7ad341bf03aefb31eeb7a54ec43d91");
        compareWithBaseline(93, Map.of("n11", "2", "n12", "12", "n21", "2", "n22", "12", "pr1", "0"),
            "8e5e1dcf31dc4bb9d815b811742e044078f778632da76f79a3cedfa219d4c341",
            "513b7269c478bf6e564457943c03c26cdefc0db64df744268c58d1f0efd7c3a0");
        compareWithBaseline(42, Map.of("duration", "6"),
            "79367ad64e6549635bf87d508272d084654f20c9236fc6b1c64521d3a6021a93",
            "e348efde7fc2c6ee95be9257089e6649b3d64a41c56df34544fdb3504f758cd6");
        compareWithBaseline(42, Map.of("duration", "6.5"),
            "05eaa58c11cdd856473874de7d7d650f8f934cf3028ee54a928fead55cd16ac0",
            "9cc1776cf4e49bd26cf65fff10fd65cd83c344e2fb49a86f509ce0b52053dd3c");
    }

    @Test
    void calendarJumpsToArrivalsAndKeepsTheEventAtTheHorizon() {
        var parameters = ParameterCatalog.defaultValues();
        parameters.put("duration", "10.5");
        var studio = new Studio(ParameterCatalog.parse(parameters), 42);
        assertEquals(0, studio.snapshot().tick());
        assertTrue(studio.advanceToNextEvent());
        assertEquals(13, studio.snapshot().tick());
        assertTrue(studio.advanceToNextEvent());
        assertEquals(21, studio.snapshot().tick());
        assertEquals(2, studio.snapshot().statistics().arrived());
        assertFalse(studio.advanceToNextEvent());
    }

    private void compareWithBaseline(int seed, Map<String, String> overrides, String framesHash, String csvHash)
            throws Exception {
        var parameters = ParameterCatalog.defaultValues();
        parameters.putAll(overrides);
        var result = new SimulationService().run(ParameterCatalog.parse(parameters), seed);
        String scenario = "seed=" + seed + ", " + overrides;
        assertEquals(framesHash, sha256(new ObjectMapper().writeValueAsBytes(result.frames())), "Кадры: " + scenario);
        byte[] csv = new CsvExporter().export(result).getBytes(StandardCharsets.UTF_8);
        assertEquals(csvHash, sha256(csv), "CSV: " + scenario);
    }

    private String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}
