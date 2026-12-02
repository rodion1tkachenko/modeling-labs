package ru.studio.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import ru.studio.service.SimulationService;
import ru.studio.web.ParameterCatalog;

/** JSON-результат с конфигурацией и последовательностью состояний. */
public record ExperimentDto(Map<String, BigDecimal> config, List<SnapshotDto> frames,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Integer seed) {
    public static ExperimentDto from(SimulationService.Result result) {
        return new ExperimentDto(ParameterCatalog.values(result.config()),
            result.frames().stream().map(SnapshotDto::from).toList(), result.seed());
    }
}
