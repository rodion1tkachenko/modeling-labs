package ru.studio;

import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.studio.model.Studio;
import ru.studio.service.SimulationService;
import ru.studio.web.ParameterCatalog;

import static org.junit.jupiter.api.Assertions.*;

class SimulationTest {
    @Test
    void defaultResultAndSnapshotAreImmutable() {
        var result = new SimulationService().run(ParameterCatalog.parse(ParameterCatalog.defaultValues()));
        var last = result.frames().getLast().statistics();
        assertEquals(219, last.arrived());
        assertEquals(183, last.completed());
        assertEquals(21, last.defects());
        assertEquals(1441, result.frames().size());
        assertThrows(UnsupportedOperationException.class, () -> result.frames().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.frames().getLast().shootingCrews().clear());
    }

    @Test
    void oldSnapshotDoesNotChangeAfterNextStepOrEnd() {
        var input = ParameterCatalog.defaultValues();
        input.put("duration", "10");
        Studio studio = new Studio(ParameterCatalog.parse(input));
        var initial = studio.snapshot();
        while (!studio.isFinished()) studio.step();
        assertEquals(0, initial.tick());
        assertEquals(0, initial.statistics().arrived());
        var last = studio.snapshot();
        studio.step();
        assertEquals(last, studio.snapshot());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "0.25", "-1", "721", "NaN"})
    void rejectsInvalidTimeWithFieldKey(String invalid) {
        var input = ParameterCatalog.defaultValues();
        input.put("t2", invalid);
        var error = assertThrows(ParameterCatalog.Invalid.class, () -> ParameterCatalog.parse(input));
        assertTrue(error.errors().containsKey("t2"));
    }

    @Test
    void reportsAllInvalidFields() {
        var input = ParameterCatalog.defaultValues();
        input.put("n21", "21");
        input.put("n22", "-1");
        input.put("pr1", "12.001");
        assertEquals(3, assertThrows(ParameterCatalog.Invalid.class,
            () -> ParameterCatalog.parse(input)).errors().size());
    }

    @Test
    void appliedValuesRoundTripWithoutLosingPrecision() {
        var input = ParameterCatalog.defaultValues();
        input.put("pr1", "33.33");
        input.put("t2", "0.5");
        var config = ParameterCatalog.parse(input);
        Map<String, String> wire = ParameterCatalog.values(config).entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().toPlainString()));
        assertEquals(config, ParameterCatalog.parse(wire));
    }
}
