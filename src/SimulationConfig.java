import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Параметры одной модели. Времена в форме задаются в часах, внутри расчёта — в тактах. */
final class SimulationConfig {
    record Parameter(String key, String label, String group, String initial,
                     String min, String max, String step) {}

    static final List<Parameter> PARAMETERS = List.of(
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

    static final class Invalid extends IllegalArgumentException {
        final Map<String, String> errors;
        Invalid(Map<String, String> errors) {
            super("Проверьте параметры модели");
            this.errors = Map.copyOf(errors);
        }
    }

    private final Map<String, BigDecimal> values;

    SimulationConfig(Map<String, String> input) {
        Map<String, BigDecimal> parsed = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        for (Parameter p : PARAMETERS) {
            try {
                BigDecimal value = new BigDecimal(input.getOrDefault(p.key(), ""));
                if (value.compareTo(new BigDecimal(p.min())) < 0
                        || value.compareTo(new BigDecimal(p.max())) > 0
                        || value.remainder(new BigDecimal(p.step())).signum() != 0) {
                    errors.put(p.key(), "От " + p.min() + " до " + p.max() + ", шаг " + p.step());
                } else {
                    parsed.put(p.key(), value);
                }
            } catch (NumberFormatException e) {
                errors.put(p.key(), "Введите число");
            }
        }
        if (!errors.isEmpty()) throw new Invalid(errors);
        values = Map.copyOf(parsed);
    }

    private static Parameter time(String key, String label, String group, String initial) {
        return new Parameter(key, label, group, initial, "0.5", "720", "0.5");
    }

    static SimulationConfig defaults() {
        Map<String, String> initial = new LinkedHashMap<>();
        for (Parameter p : PARAMETERS) initial.put(p.key(), p.initial());
        return new SimulationConfig(initial);
    }

    BigDecimal value(String key) { return values.get(key); }
    int integer(String key) { return value(key).intValueExact(); }
    int ticks(String key) { return value(key).multiply(BigDecimal.valueOf(2)).intValueExact(); }
    int defectUnits() { return value("pr1").movePointRight(2).intValueExact(); }
}
