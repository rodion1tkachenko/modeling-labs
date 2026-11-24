import java.util.ArrayList;
import java.util.List;

/** Выполняет отдельный эксперимент и сохраняет его состояния и протокол. */
final class SimulationService {
    record Result(SimulationConfig config, List<String> frames, String csv) {
        String json() {
            return "{\"config\":" + Protocol.config(config) + ",\"frames\":" + Protocol.array(frames) + "}";
        }
    }

    Result run(SimulationConfig config) {
        Studio studio = new Studio(config);
        List<String> frames = new ArrayList<>();
        StringBuilder csv = new StringBuilder(
            "\uFEFFВремя (ч);Q1;Q2;Инвентарные группы;Съёмочные группы;Поступило;Готово;Возвраты;События\r\n");
        save(studio, frames, csv);
        while (studio.tick < studio.endTick) {
            studio.step();
            save(studio, frames, csv);
        }
        return new Result(config, frames, csv.toString());
    }

    private void save(Studio studio, List<String> frames, StringBuilder csv) {
        frames.add(Protocol.snapshot(studio));
        csv.append(Protocol.csvRow(studio));
    }
}
