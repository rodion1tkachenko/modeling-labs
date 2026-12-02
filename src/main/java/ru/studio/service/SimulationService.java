package ru.studio.service;

import java.util.ArrayList;
import java.util.List;
import ru.studio.model.SimulationConfig;
import ru.studio.model.Studio;
import ru.studio.model.StudioSnapshot;

/** Выполняет эксперимент независимо от HTTP и форматов вывода. */
public final class SimulationService {
    public record Result(SimulationConfig config, List<StudioSnapshot> frames, Integer seed) {
        public Result { frames = List.copyOf(frames); }
    }

    /**
     * Записывает начальный снимок, затем выполняет шаги до горизонта включительно.
     * Каждый запрос получает отдельную модель. При 720 ч результат содержит 1441 снимок,
     * незавершённые заявки остаются в последнем состоянии.
     */
    public Result run(SimulationConfig config) {
        return run(config, null);
    }

    /** При заданном seed использует случайные времена ЛР № 2. */
    public Result run(SimulationConfig config, Integer seed) {
        Studio studio = new Studio(config, seed);
        List<StudioSnapshot> frames = new ArrayList<>();
        frames.add(studio.snapshot());
        while (!studio.isFinished()) {
            studio.step();
            frames.add(studio.snapshot());
        }
        return new Result(config, frames, seed);
    }
}
