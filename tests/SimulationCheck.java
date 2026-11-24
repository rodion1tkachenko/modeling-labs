import java.util.LinkedHashMap;
import java.util.Map;

/** Проверки параметризации без сторонних тестовых библиотек. Запуск: ./test.command. */
public class SimulationCheck {
    static Map<String, String> defaults() {
        Map<String, String> values = new LinkedHashMap<>();
        for (var p : SimulationConfig.PARAMETERS) values.put(p.key(), p.initial());
        return values;
    }

    static Studio simulate(Map<String, String> values) {
        Studio studio = new Studio(new SimulationConfig(values));
        while (studio.tick < studio.endTick) {
            studio.step();
            long busy = studio.prep.stream().filter(c -> c.job != null).count()
                + studio.film.stream().filter(c -> c.job != null).count();
            check(studio.arrived == studio.ready + studio.q1.size() + studio.q2.size() + busy,
                "Баланс заявок нарушен");
        }
        return studio;
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        Studio baseline = simulate(defaults());
        check(baseline.arrived == 219 && baseline.ready == 183 && baseline.faults == 21,
            "Изменился результат защищённой модели");
        var result = new SimulationService().run(SimulationConfig.defaults());
        check(result.frames().size() == 1441, "Нужны начальный и конечный снимки");
        check(result.csv().lines().count() == 1442, "Неверное число строк CSV");

        var values = defaults();
        values.put("t12", "14");
        Studio changed = simulate(values);
        check(changed.arrived == 210, "Интервал 14 ч не применился");
        check(changed.periods[1] == 28, "Неверное преобразование часов в такты");

        values = defaults();
        values.put("pr1", "0");
        check(simulate(values).faults == 0, "При 0% есть возвраты");
        values.put("pr1", "100");
        Studio allFaults = simulate(values);
        check(allFaults.faults == allFaults.checks, "При 100% не все проверки дают возврат");

        values = defaults();
        values.put("n11", "20");
        values.put("n21", "20");
        values.put("n12", "0");
        values.put("n22", "0");
        values.put("t2", "0.5");
        values.put("t31", "1.5");
        values.put("t4", "0.5");
        values.put("t5", "0.5");
        values.put("duration", "80.5");
        Studio manyCrews = simulate(values);
        check(manyCrews.prep.size() == 21 && manyCrews.film.size() == 20, "Неверное число групп");
        check(manyCrews.tick == 161 && manyCrews.fast > 0, "Дробные времена или порог не применились");

        values = defaults();
        values.put("n11", "1");
        values.put("n21", "1");
        values.put("n12", "0");
        Studio temporary = simulate(values);
        check(temporary.temporary > 0, "Не включается временная пара");

        for (String invalid : new String[]{"", "0", "0.25", "-1", "721", "NaN"}) {
            values = defaults();
            values.put("t2", invalid);
            try {
                new SimulationConfig(values);
                throw new AssertionError("Принято неверное время: " + invalid);
            } catch (SimulationConfig.Invalid e) {
                check(e.errors.containsKey("t2"), "Ошибка не привязана к полю");
            }
        }
        values = defaults();
        values.put("n21", "21");
        values.put("n22", "-1");
        values.put("pr1", "12.001");
        try {
            new SimulationConfig(values);
            throw new AssertionError("Приняты неверные значения");
        } catch (SimulationConfig.Invalid e) {
            check(e.errors.size() == 3, "Не все ошибки возвращены");
        }
        System.out.println("OK: исходная модель, параметры, баланс, CSV и ошибки ввода");
    }
}
