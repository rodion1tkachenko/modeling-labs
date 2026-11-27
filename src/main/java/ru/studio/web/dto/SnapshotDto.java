package ru.studio.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import ru.studio.model.Job;
import ru.studio.model.MaterialCategory;
import ru.studio.model.Operation;
import ru.studio.model.SimulationConfig;
import ru.studio.model.StudioSnapshot;

/** Поля ответа браузеру. Подписи независимы от идентификаторов операций и категорий. */
public record SnapshotDto(
        double time, List<JobDto> q1, List<JobDto> q2,
        List<CrewDto> prep, List<CrewDto> film,
        int arrived, int ready, int faults, double temp, double fast,
        @JsonProperty("wait") double averageWait,
        List<StudioSnapshot.Transition> moves, List<String> events) {

    public record JobDto(int id, MaterialCategory category, String categoryLabel,
                         boolean repair, int enteredTick) {
        static JobDto from(Job job) {
            return new JobDto(job.id(), job.category(), job.category().label(), job.repair(), job.enteredTick());
        }
    }

    public record CrewDto(String name, JobDto job, Operation operation, double remainingHours) {
        static CrewDto from(StudioSnapshot.CrewState crew) {
            return new CrewDto(crew.name(), crew.job() == null ? null : JobDto.from(crew.job()),
                crew.operation(), SimulationConfig.hours(crew.remainingTicks()));
        }
    }

    public static SnapshotDto from(StudioSnapshot frame) {
        var stats = frame.statistics();
        return new SnapshotDto(SimulationConfig.hours(frame.tick()),
            frame.preparationQueue().stream().map(JobDto::from).toList(),
            frame.shootingQueue().stream().map(JobDto::from).toList(),
            frame.preparationCrews().stream().map(CrewDto::from).toList(),
            frame.shootingCrews().stream().map(CrewDto::from).toList(),
            stats.arrived(), stats.completed(), stats.defects(),
            stats.temporaryShare(), stats.acceleratedShare(), stats.averageWaitingHours(),
            frame.transitions(), frame.events());
    }
}
