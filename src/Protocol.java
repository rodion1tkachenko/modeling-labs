import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Представление расчёта для браузера и CSV. */
final class Protocol {
    static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    static String array(List<String> items) {
        return "[" + String.join(",", items) + "]";
    }

    static String queue(List<Studio.Job> jobs) {
        return array(jobs.stream().map(job ->
            quote("№" + job.id() + " · " + Studio.TYPES[job.type()]
                + (job.repair() ? " · исправление" : ""))
        ).toList());
    }

    static String crews(List<Studio.Crew> crews, int tick) {
        return array(crews.stream().map(crew -> {
            String task = crew.job == null ? "" : "№" + crew.job.id() + " · " + crew.operation;
            double remaining = crew.job == null ? 0 : (crew.end - tick) / 2.0;
            return array(List.of(quote(crew.name), quote(task), String.valueOf(remaining)));
        }).toList());
    }

    static String moves(Studio studio) {
        return array(studio.moves.stream().map(move ->
            array(List.of(String.valueOf(move.job()), quote(move.from()), quote(move.to())))
        ).toList());
    }

    static String snapshot(Studio s) {
        return "{\"time\":" + s.tick / 2.0
            + ",\"q1\":" + queue(s.q1) + ",\"q2\":" + queue(s.q2)
            + ",\"prep\":" + crews(s.prep, s.tick) + ",\"film\":" + crews(s.film, s.tick)
            + ",\"arrived\":" + s.arrived + ",\"ready\":" + s.ready + ",\"faults\":" + s.faults
            + ",\"temp\":" + ratio(s.temporary, s.prepared)
            + ",\"fast\":" + ratio(s.fast, s.shoots)
            + ",\"wait\":" + ratio(s.waitTicks, s.visits) / 2
            + ",\"moves\":" + moves(s)
            + ",\"events\":" + array(s.events.stream().map(Protocol::quote).toList()) + "}";
    }

    private static double ratio(long count, int total) {
        return total == 0 ? 0 : (double) count / total;
    }

    private static String crewStates(List<Studio.Crew> crews) {
        return crews.stream().map(crew ->
            crew.name + " " + (crew.job == null ? "свободна" : "№" + crew.job.id() + " " + crew.operation)
        ).collect(Collectors.joining(" | "));
    }

    static String config(SimulationConfig config) {
        return "{" + SimulationConfig.PARAMETERS.stream()
            .map(p -> quote(p.key()) + ":" + config.value(p.key()).toPlainString())
            .collect(Collectors.joining(",")) + "}";
    }

    static String parameters() {
        return array(SimulationConfig.PARAMETERS.stream().map(p ->
            "{\"key\":" + quote(p.key()) + ",\"label\":" + quote(p.label())
            + ",\"group\":" + quote(p.group()) + ",\"initial\":" + p.initial()
            + ",\"min\":" + p.min() + ",\"max\":" + p.max() + ",\"step\":" + p.step() + "}"
        ).toList());
    }

    static String errors(Map<String, String> errors) {
        return "{\"errors\":{" + errors.entrySet().stream()
            .map(e -> quote(e.getKey()) + ":" + quote(e.getValue()))
            .collect(Collectors.joining(",")) + "}}";
    }

    static String csvRow(Studio s) {
        return s.tick / 2.0 + ";" + s.q1.size() + ";" + s.q2.size() + ";"
            + crewStates(s.prep) + ";" + crewStates(s.film) + ";" + s.arrived + ";"
            + s.ready + ";" + s.faults + ";" + String.join(" | ", s.events) + "\r\n";
    }
}
