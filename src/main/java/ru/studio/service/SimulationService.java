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
     * Записывает начальный снимок, затем выполняет шаги ЛР № 1 до горизонта включительно.
     * Каждый запрос получает отдельную модель. При 720 ч результат содержит 1441 снимок,
     * незавершённые заявки остаются в последнем состоянии.
     */
    public Result run(SimulationConfig config) {
        return run(config, null);
    }

    /**
     * При заданном seed выполняет ЛР № 2 по календарю событий.
     * В обоих режимах возвращает снимки каждые 0,5 ч для интерфейса и протокола.
     */
    public Result run(SimulationConfig config, Integer seed) {
        Studio studio = new Studio(config, seed);
        List<StudioSnapshot> frames = new ArrayList<>();
        frames.add(studio.snapshot());
        if (seed == null) {
            while (!studio.isFinished()) {
                studio.step();
                frames.add(studio.snapshot());
            }
        } else {
            collectEventFrames(studio, frames, config.durationTicks());
        }
        return new Result(config, frames, seed);
    }

    /** Записывает состояния после событий и заполняет промежутки между ними кадрами наблюдения. */
    private void collectEventFrames(Studio studio, List<StudioSnapshot> frames, int durationTicks) {
        StudioSnapshot lastEventFrame = frames.getLast();
        while (studio.advanceToNextEvent()) {
            StudioSnapshot frame = studio.snapshot();
            appendIdleFrames(frames, lastEventFrame, frame.tick());
            frames.add(frame);
            lastEventFrame = frame;
        }
        appendIdleFrames(frames, lastEventFrame, durationTicks + 1);
    }

    private void appendIdleFrames(List<StudioSnapshot> frames, StudioSnapshot lastEventFrame, int endExclusive) {
        for (int tick = lastEventFrame.tick() + 1; tick < endExclusive; tick++) {
            frames.add(lastEventFrame.atIdleTick(tick));
        }
    }
}
