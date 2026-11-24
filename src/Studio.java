import java.util.*;

/** Один такт равен половине модельного часа. */
final class Studio {
    final SimulationConfig config;
    final int endTick;
    final int[] periods, filmTimes;
    static final String[] TYPES = {"Ролики", "Короткий метр", "Средний метр", "Полный метр"};
    record Job(int id, int type, boolean repair, int entered) {
        Job enqueue(int tick, boolean fix) { return new Job(id, type, fix, tick); }
    }
    static final class Crew {
        final String name;
        Job job;
        int end;
        String operation = "";
        Crew(String name) { this.name = name; }
    }
    record Move(int job, String from, String to) {}
    final List<Move> moves = new ArrayList<>();

    int tick, arrived, ready, checks, faults, prepared, temporary, shoots, fast, visits;
    long waitTicks;
    final List<Job> q1 = new ArrayList<>(), q2 = new ArrayList<>();
    final List<Crew> prep;
    final List<Crew> film;
    final List<String> events = new ArrayList<>();

    Studio(SimulationConfig config) {
        this.config = config;
        endTick = config.ticks("duration");
        periods = new int[]{config.ticks("t11"), config.ticks("t12"), config.ticks("t13"), config.ticks("t14")};
        filmTimes = new int[]{config.ticks("t31"), config.ticks("t32"), config.ticks("t33"), config.ticks("t34")};
        prep = crews("И", config.integer("n11"));
        prep.add(new Crew("В1 + В2"));
        film = crews("С", config.integer("n21"));
    }
    static List<Crew> crews(String prefix, int count) {
        List<Crew> result = new ArrayList<>();
        for (int i = 1; i <= count; i++) result.add(new Crew(prefix + i));
        return result;
    }
    void step() {
        if (tick >= endTick) return;
        tick++;
        events.clear();
        moves.clear();
        for (Crew c : prep) if (finishes(c)) {
            q2.add(c.job.enqueue(tick,false));
            move(c.job, c.name, "Q2", c.name + " завершила подготовку → Q2");
            c.job = null;
        }
        for (Crew c : film) if (finishes(c)) {
            Job j = c.job;
            c.job = null;
            // Целочисленный накопитель доли. Например, 12% = 1200 / 10000.
            if (!j.repair && (++checks * config.defectUnits() / 10000 > faults)) {
                faults++;
                q2.add(j.enqueue(tick,true));
                move(j, c.name, "Q2", c.name + " завершила съёмку · недочёты → хвост Q2");
            } else {
                ready++;
                move(j, c.name, "Выход", c.name + (j.repair ? " завершила исправление" : " завершила съёмку") + " → выход");
            }
        }
        for (int type = 0; type < periods.length; type++) if (tick % periods[type] == 0) {
            Job j = new Job(++arrived,type,false,tick);
            q1.add(j);
            move(j,TYPES[type],"Q1","Поступление → Q1");
        }
        q2.sort(Comparator.comparingInt(Job::entered).thenComparingInt(Job::id));
        for (int i = 0; i < prep.size(); i++) {
            Crew c = prep.get(i);
            if (c.job != null || q1.isEmpty() || (i == config.integer("n11") && q1.size() <= config.integer("n12"))) continue;
            start(c,q1,config.ticks("t2"),"Подготовка");
            prepared++;
            if (i == config.integer("n11")) temporary++;
        }
        for (Crew c : film) {
            if (c.job != null || q2.isEmpty()) continue;
            Job j = q2.getFirst();
            if (j.repair) start(c,q2,config.ticks("t5"),"Исправление");
            else {
                boolean accelerated = q2.size() > config.integer("n22");
                shoots++;
                if (accelerated) fast++;
                start(c,q2,accelerated ? config.ticks("t4") : filmTimes[j.type],accelerated ? "Ускоренная съёмка" : "Съёмка");
            }
        }
    }
    boolean finishes(Crew c) { return c.job != null && c.end == tick; }
    void start(Crew c, List<Job> queue, int durationTicks, String operation) {
        Job j = queue.removeFirst();
        visits++;
        waitTicks += tick - j.entered;
        c.job = j;
        c.end = tick + durationTicks;
        c.operation = operation;
        move(j,queue == q1 ? "Q1" : "Q2",c.name,c.name + " · " + operation + " на " + durationTicks / 2.0 + " ч");
    }
    void move(Job j, String from, String to, String message) {
        moves.add(new Move(j.id(), from, to));
        events.add("№" + j.id + " · " + TYPES[j.type] + " · " + message); }
}
