import java.util.*;

/** Один такт равен половине модельного часа. */
final class Studio {
    static final int END = 1440;
    static final int[] PERIOD = {10, 12, 14, 20}, FILM = {14, 16, 20, 40};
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
    final List<Crew> prep = crews("И1","И2","И3","В1 + В2");
    final List<Crew> film = crews("С1","С2","С3","С4","С5","С6");
    final List<String> events = new ArrayList<>();

    static List<Crew> crews(String... names) { return Arrays.stream(names).map(Crew::new).toList(); }
    void step() {
        if (tick >= END) return;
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
            // Накопленная доля 3/25. Решение принимается только при первичной проверке.
            if (!j.repair && (++checks * 3 / 25 > faults)) {
                faults++;
                q2.add(j.enqueue(tick,true));
                move(j, c.name, "Q2", c.name + " завершила съёмку · недочёты → хвост Q2");
            } else {
                ready++;
                move(j, c.name, "Выход", c.name + (j.repair ? " завершила исправление" : " завершила съёмку") + " → выход");
            }
        }
        for (int type = 0; type < PERIOD.length; type++) if (tick % (2 * PERIOD[type]) == 0) {
            Job j = new Job(++arrived,type,false,tick);
            q1.add(j);
            move(j,TYPES[type],"Q1","Поступление → Q1");
        }
        q2.sort(Comparator.comparingInt(Job::entered).thenComparingInt(Job::id));
        for (int i = 0; i < prep.size(); i++) {
            Crew c = prep.get(i);
            if (c.job != null || q1.isEmpty() || (i == 3 && q1.size() <= 12)) continue;
            start(c,q1,14,"Подготовка");
            prepared++;
            if (i == 3) temporary++;
        }
        for (Crew c : film) {
            if (c.job != null || q2.isEmpty()) continue;
            Job j = q2.getFirst();
            if (j.repair) start(c,q2,8,"Исправление");
            else {
                boolean accelerated = q2.size() > 12;
                shoots++;
                if (accelerated) fast++;
                start(c,q2,accelerated ? 14 : FILM[j.type],accelerated ? "Ускоренная съёмка" : "Съёмка");
            }
        }
    }
    boolean finishes(Crew c) { return c.job != null && c.end == tick; }
    void start(Crew c, List<Job> queue, int hours, String operation) {
        Job j = queue.removeFirst();
        visits++;
        waitTicks += tick - j.entered;
        c.job = j;
        c.end = tick + 2 * hours;
        c.operation = operation;
        move(j,queue == q1 ? "Q1" : "Q2",c.name,c.name + " · " + operation + " на " + hours + " ч");
    }
    void move(Job j, String from, String to, String message) {
        moves.add(new Move(j.id(), from, to));
        events.add("№" + j.id + " · " + TYPES[j.type] + " · " + message); }
}
