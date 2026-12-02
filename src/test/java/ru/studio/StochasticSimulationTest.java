package ru.studio;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.studio.model.Lab2Timings;
import ru.studio.model.Lab2Timings.Variable;
import ru.studio.model.MaterialCategory;
import ru.studio.service.CsvExporter;
import ru.studio.service.GeneratorDiagnostics;
import ru.studio.service.SimulationService;
import ru.studio.web.ParameterCatalog;

import static org.junit.jupiter.api.Assertions.*;

class StochasticSimulationTest {
    @Test
    void runIsReproducibleAndSchedulesSuccessiveArrivalsFromSampledIntervals() {
        var service = new SimulationService();
        var config = ParameterCatalog.parse(ParameterCatalog.defaultValues());
        var result = service.run(config, 42);
        assertEquals(result.frames(), service.run(config, 42).frames());
        assertNotEquals(result.frames(), service.run(config, 43).frames());
        assertEquals(1441, result.frames().size());

        var timings = new Lab2Timings(42);
        var source = MaterialCategory.values()[1].label();
        var arrivals = result.frames().stream().filter(frame -> frame.transitions().stream()
            .anyMatch(move -> move.from().equals(source) && move.to().equals("Q1"))).map(frame -> frame.tick()).toList();
        List<Integer> expected = new ArrayList<>();
        int tick = 0;
        while (true) {
            tick += (int) Math.max(1, Math.round(2 * timings.sample(Variable.T12)));
            if (tick > config.durationTicks()) break;
            expected.add(tick);
        }
        assertEquals(expected, arrivals);
        assertTrue(result.frames().stream().flatMap(frame -> frame.events().stream())
            .anyMatch(event -> event.contains(" · Подготовка на ") && !event.endsWith(" на 14.0 ч")));

        var last = result.frames().getLast();
        long busy = java.util.stream.Stream.concat(last.preparationCrews().stream(), last.shootingCrews().stream())
            .filter(crew -> crew.job() != null).count();
        assertEquals(last.statistics().arrived(), last.statistics().completed() + busy
            + last.preparationQueue().size() + last.shootingQueue().size());
        var csv = new CsvExporter().export(result);
        assertEquals(1442, csv.lines().count());
        assertTrue(csv.lines().findFirst().orElseThrow().endsWith(";Seed"));
        assertTrue(csv.lines().skip(1).allMatch(line -> line.endsWith(";42")));
    }

    @Test
    void checksEveryAssignedVariableAndAccountsForEverySample() {
        var result = new GeneratorDiagnostics().run(42);
        assertEquals(9, result.checks().size());
        assertEquals(19, result.degrees());
        var featureFilm = result.checks().stream().filter(check -> check.variable().equals("t34")).findFirst().orElseThrow();
        assertEquals(4 * Math.PI / Math.sqrt(3), featureFilm.expectedDeviation(), 1e-10);
        for (var check : result.checks()) {
            assertEquals(20, check.histogram().size());
            assertEquals(result.sampleSize(), check.histogram().stream().mapToInt(GeneratorDiagnostics.Bar::count).sum());
            assertEquals(result.sampleSize(), check.observed().stream().mapToInt(Integer::intValue).sum());
            double chiSquare = check.observed().stream()
                .mapToDouble(n -> Math.pow(n - check.expectedCount(), 2) / check.expectedCount()).sum();
            assertEquals(chiSquare, check.chiSquare(), 1e-10);
            assertEquals(30.1435, check.critical(), 1e-4);
            assertTrue(check.pValue() >= 0 && check.pValue() <= 1);
        }
    }

    @Test
    void advancingOneStreamLeavesOtherVariablesAtTheirOriginalPosition() {
        var timings = new Lab2Timings(42);
        for (int i = 0; i < 50; i++) timings.sample(Variable.T11);
        assertEquals(new Lab2Timings(42).sample(Variable.T12), timings.sample(Variable.T12));
    }
}
