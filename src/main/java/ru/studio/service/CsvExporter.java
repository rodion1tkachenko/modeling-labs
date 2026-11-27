package ru.studio.service;

import java.util.List;
import java.util.stream.Collectors;
import ru.studio.model.StudioSnapshot;
import ru.studio.model.SimulationConfig;

/** Формирует протокол из уже рассчитанных снимков. */
public final class CsvExporter {
    /**
     * Возвращает полный CSV, включая начальное состояние, BOM и окончания CRLF.
     * Порядок колонок и текст операций совпадают с защищённой версией.
     */
    public String export(SimulationService.Result result) {
        StringBuilder csv = new StringBuilder(
            "\uFEFFВремя (ч);Q1;Q2;Инвентарные группы;Съёмочные группы;Поступило;Готово;Возвраты;События\r\n");
        for (StudioSnapshot frame : result.frames()) {
            var stats = frame.statistics();
            csv.append(SimulationConfig.hours(frame.tick())).append(';')
                .append(frame.preparationQueue().size()).append(';')
                .append(frame.shootingQueue().size()).append(';')
                .append(crewStates(frame.preparationCrews())).append(';')
                .append(crewStates(frame.shootingCrews())).append(';')
                .append(stats.arrived()).append(';').append(stats.completed()).append(';')
                .append(stats.defects()).append(';')
                .append(String.join(" | ", frame.events())).append("\r\n");
        }
        return csv.toString();
    }

    private String crewStates(List<StudioSnapshot.CrewState> crews) {
        return crews.stream().map(crew ->
            crew.name() + " " + (crew.job() == null ? "свободна"
                : "№" + crew.job().id() + " " + crew.operation().label())
        ).collect(Collectors.joining(" | "));
    }
}
