package ru.studio.model;

import java.util.Map;

/**
 * Проверенные параметры одного эксперимента.
 * Все длительности заданы целым числом тактов по 0,5 часа.
 * Проверка пользовательского ввода выполняется до создания конфигурации.
 */
public record SimulationConfig(
        Map<MaterialCategory, MaterialTiming> materials,
        int preparationTicks,
        int permanentPreparationCrews,
        int temporaryCrewThreshold,
        int shootingCrews,
        int acceleratedShootingThreshold,
        int acceleratedShootingTicks,
        int defectUnits,
        int repairTicks,
        int durationTicks) {

    public record MaterialTiming(int arrivalIntervalTicks, int shootingTicks) {}

    public SimulationConfig {
        materials = Map.copyOf(materials);
    }

    public MaterialTiming timing(MaterialCategory category) { return materials.get(category); }

    public static double hours(int ticks) { return ticks / 2.0; }
}
