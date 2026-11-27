package ru.studio.web;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.studio.model.MaterialCategory;
import ru.studio.model.SimulationConfig;

/** Обозначения из методички и правила ввода на границе HTTP. */
public final class ParameterCatalog {
    public record Parameter(String key, String label, String group, BigDecimal initial,
                            BigDecimal min, BigDecimal max, BigDecimal step) {
        Parameter(String key, String label, String group, String initial,
                  String min, String max, String step) {
            this(key, label, group, new BigDecimal(initial), new BigDecimal(min),
                new BigDecimal(max), new BigDecimal(step));
        }
    }

    public static final class Invalid extends IllegalArgumentException {
        private final Map<String, String> errors;
        Invalid(Map<String, String> errors) {
            super("Проверьте параметры модели");
            this.errors = Map.copyOf(errors);
        }
        public Map<String, String> errors() { return errors; }
    }

    public static final List<Parameter> PARAMETERS = List.of(
        time("t11", "t11 — интервал роликов, ч", "Поступление", "10"),
        time("t12", "t12 — интервал короткого метра, ч", "Поступление", "12"),
        time("t13", "t13 — интервал среднего метра, ч", "Поступление", "14"),
        time("t14", "t14 — интервал полного метра, ч", "Поступление", "20"),
        time("t2", "t2 — подготовка, ч", "Подготовка", "14"),
        new Parameter("n11", "n11 — основные инвентарные группы", "Подготовка", "3", "1", "20", "1"),
        new Parameter("n12", "n12 — порог временной пары (Q1 >)", "Подготовка", "12", "0", "1000", "1"),
        time("t31", "t31 — съёмка роликов, ч", "Съёмки", "14"),
        time("t32", "t32 — съёмка короткого метра, ч", "Съёмки", "16"),
        time("t33", "t33 — съёмка среднего метра, ч", "Съёмки", "20"),
        time("t34", "t34 — съёмка полного метра, ч", "Съёмки", "40"),
        new Parameter("n21", "n21 — съёмочные группы", "Съёмки", "6", "1", "20", "1"),
        new Parameter("n22", "n22 — порог ускорения (Q2 >)", "Съёмки", "12", "0", "1000", "1"),
        time("t4", "t4 — ускоренная съёмка, ч", "Съёмки", "14"),
        new Parameter("pr1", "pr1 — недочёты, %", "Исправление", "12", "0", "100", "0.01"),
        time("t5", "t5 — исправление, ч", "Исправление", "8"),
        time("duration", "Длительность эксперимента, ч", "Эксперимент", "720")
    );

    private static Parameter time(String key, String label, String group, String initial) {
        return new Parameter(key, label, group, initial, "0.5", "720", "0.5");
    }

    public static Map<String, String> defaultValues() {
        Map<String, String> result = new LinkedHashMap<>();
        for (Parameter p : PARAMETERS) result.put(p.key(), p.initial().toPlainString());
        return result;
    }

    /**
     * Проверяет полный набор полей формы и преобразует часы в целые такты.
     * Все ошибки возвращаются одновременно с ключами полей. Пустые и пропущенные
     * значения считаются ошибкой, неизвестные ключи не участвуют в расчёте.
     */
    public static SimulationConfig parse(Map<String, String> input) {
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        for (Parameter p : PARAMETERS) {
            try {
                BigDecimal value = new BigDecimal(input.getOrDefault(p.key(), ""));
                if (value.compareTo(p.min()) < 0 || value.compareTo(p.max()) > 0
                        || value.remainder(p.step()).signum() != 0) {
                    errors.put(p.key(), "От " + p.min() + " до " + p.max() + ", шаг " + p.step());
                } else {
                    values.put(p.key(), value);
                }
            } catch (NumberFormatException e) {
                errors.put(p.key(), "Введите число");
            }
        }
        if (!errors.isEmpty()) throw new Invalid(errors);
        var timings = new EnumMap<MaterialCategory, SimulationConfig.MaterialTiming>(MaterialCategory.class);
        for (MaterialCategory category : MaterialCategory.values()) {
            int number = category.ordinal() + 1;
            timings.put(category, new SimulationConfig.MaterialTiming(
                ticks(values.get("t1" + number)), ticks(values.get("t3" + number))));
        }
        return new SimulationConfig(timings, ticks(values.get("t2")),
            values.get("n11").intValueExact(), values.get("n12").intValueExact(),
            values.get("n21").intValueExact(), values.get("n22").intValueExact(),
            ticks(values.get("t4")), values.get("pr1").movePointRight(2).intValueExact(),
            ticks(values.get("t5")), ticks(values.get("duration")));
    }

    private static int ticks(BigDecimal hours) {
        return hours.multiply(BigDecimal.valueOf(2)).intValueExact();
    }

    /** Возвращает применённую конфигурацию с прежними ключами формы и единицами измерения. */
    public static Map<String, BigDecimal> values(SimulationConfig config) {
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        for (MaterialCategory category : MaterialCategory.values()) {
            int number = category.ordinal() + 1;
            values.put("t1" + number, hours(config.timing(category).arrivalIntervalTicks()));
            values.put("t3" + number, hours(config.timing(category).shootingTicks()));
        }
        values.put("t2", hours(config.preparationTicks()));
        values.put("n11", BigDecimal.valueOf(config.permanentPreparationCrews()));
        values.put("n12", BigDecimal.valueOf(config.temporaryCrewThreshold()));
        values.put("n21", BigDecimal.valueOf(config.shootingCrews()));
        values.put("n22", BigDecimal.valueOf(config.acceleratedShootingThreshold()));
        values.put("t4", hours(config.acceleratedShootingTicks()));
        values.put("pr1", BigDecimal.valueOf(config.defectUnits(), 2).stripTrailingZeros());
        values.put("t5", hours(config.repairTicks()));
        values.put("duration", hours(config.durationTicks()));
        return values;
    }

    private static BigDecimal hours(int ticks) {
        return BigDecimal.valueOf(ticks).divide(BigDecimal.valueOf(2));
    }
}
