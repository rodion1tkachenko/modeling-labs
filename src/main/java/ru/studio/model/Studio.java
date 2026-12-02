package ru.studio.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Модель киностудии. Один экземпляр обслуживает один эксперимент. */
public final class Studio {
    private final SimulationConfig config;
    private final Lab2Timings stochastic;
    private final int[] nextArrivals = new int[MaterialCategory.values().length];
    private final List<Job> preparationQueue = new ArrayList<>();
    private final List<Job> shootingQueue = new ArrayList<>();
    private final List<Crew> preparationCrews;
    private final List<Crew> shootingCrews;
    private final List<StudioSnapshot.Transition> transitions = new ArrayList<>();
    private final List<String> events = new ArrayList<>();

    private int tick;
    private int arrived, completed, checks, defects;
    private int preparations, temporaryPreparations, shootings, acceleratedShootings, queueVisits;
    private long waitingTicks;

    public Studio(SimulationConfig config) {
        this(config, null);
    }

    public Studio(SimulationConfig config, Integer seed) {
        this.config = config;
        stochastic = seed == null ? null : new Lab2Timings(seed);
        for (MaterialCategory category : MaterialCategory.values()) scheduleArrival(category);
        preparationCrews = createCrews("И", config.permanentPreparationCrews());
        preparationCrews.add(new Crew("В1 + В2"));
        shootingCrews = createCrews("С", config.shootingCrews());
    }

    private static List<Crew> createCrews(String prefix, int count) {
        List<Crew> crews = new ArrayList<>();
        for (int number = 1; number <= count; number++) crews.add(new Crew(prefix + number));
        return crews;
    }

    public boolean isFinished() { return tick >= config.durationTicks(); }

    /**
     * Продвигает время на 0,5 часа и выполняет все активности в фиксированном порядке.
     * Сначала завершается подготовка, затем съёмки и исправления, затем приходят заявки.
     * После упорядочивания Q2 назначаются инвентарные и съёмочные группы по номеру.
     * После конца эксперимента вызов сохраняет последнее состояние.
     */
    public void step() {
        if (isFinished()) return;
        tick++;
        events.clear();
        transitions.clear();
        finishPreparation();
        finishShootingAndRepairs();
        acceptArrivals();
        sortShootingQueue();
        assignPreparationCrews();
        assignShootingCrews();
    }

    /** Освобождает завершившие подготовку группы и передаёт их заявки в Q2. */
    private void finishPreparation() {
        for (Crew crew : preparationCrews) {
            if (!crew.finishesAt(tick)) continue;
            Job job = crew.release();
            shootingQueue.add(job.enterQueue(tick, false));
            recordTransition(job, crew.name(), "Q2", crew.name() + " завершила подготовку → Q2");
        }
    }

    /**
     * Освобождает съёмочные группы в порядке номеров. Первичный материал проверяется один раз.
     * Недочёты направляют ту же заявку в Q2, исправление сразу завершает обслуживание.
     */
    private void finishShootingAndRepairs() {
        for (Crew crew : shootingCrews) {
            if (!crew.finishesAt(tick)) continue;
            Job job = crew.release();
            if (!job.repair() && hasDefectAtNextCheck()) {
                defects++;
                shootingQueue.add(job.enterQueue(tick, true));
                recordTransition(job, crew.name(), "Q2",
                    crew.name() + " завершила съёмку · недочёты → хвост Q2");
            } else {
                completed++;
                String action = job.repair() ? " завершила исправление" : " завершила съёмку";
                recordTransition(job, crew.name(), "Выход", crew.name() + action + " → выход");
            }
        }
    }

    /**
     * Учитывает очередную первичную проверку и определяет недочёт накоплением доли.
     * 1200 единиц означают 12%: проверки 9, 17, 25 дают возврат.
     * Исправленные материалы этот метод повторно не вызывают.
     */
    private boolean hasDefectAtNextCheck() {
        checks++;
        return checks * config.defectUnits() / 10000 > defects;
    }

    /**
     * Создаёт заявки в запланированные сроки. После поступления назначает следующее.
     * При совпадении времени номера выдаются в порядке MaterialCategory.
     */
    private void acceptArrivals() {
        for (MaterialCategory category : MaterialCategory.values()) {
            if (tick != nextArrivals[category.ordinal()]) continue;
            Job job = new Job(++arrived, category, false, tick);
            preparationQueue.add(job);
            recordTransition(job, category.label(), "Q1", "Поступление → Q1");
            scheduleArrival(category);
        }
    }

    private void scheduleArrival(MaterialCategory category) {
        int interval = stochastic == null ? config.timing(category).arrivalIntervalTicks() : stochastic.arrival(category);
        nextArrivals[category.ordinal()] = tick + interval;
    }

    /**
     * Сортирует Q2 по времени последнего входа, при совпадении — по номеру заявки.
     * Возвраты имеют равный приоритет. Сохраняется правило разрешения совпадений
     * защищённой версии, в том числе при одновременных завершениях разных групп.
     */
    private void sortShootingQueue() {
        shootingQueue.sort(Comparator.comparingInt(Job::enteredTick).thenComparingInt(Job::id));
    }

    /**
     * Назначает свободные основные группы первыми, затем временную пару.
     * Пара берёт одну заявку, только если после выдачи основным в Q1 строго больше порога.
     * Уже начатая работа завершается независимо от последующего уменьшения очереди.
     */
    private void assignPreparationCrews() {
        for (int index = 0; index < preparationCrews.size(); index++) {
            Crew crew = preparationCrews.get(index);
            boolean temporary = index == config.permanentPreparationCrews();
            if (!crew.isFree() || preparationQueue.isEmpty()) continue;
            if (temporary && preparationQueue.size() <= config.temporaryCrewThreshold()) continue;
            int duration = stochastic == null ? config.preparationTicks() : stochastic.preparation();
            startOperation(crew, preparationQueue, "Q1", duration, Operation.PREPARATION);
            preparations++;
            if (temporary) temporaryPreparations++;
        }
    }

    /**
     * Выдаёт головную заявку каждой свободной группе в порядке номеров.
     * Порог ускорения проверяется до извлечения каждой первичной заявки из Q2.
     * Исправление занимает ту же общую группу на фиксированное время независимо от порога.
     */
    private void assignShootingCrews() {
        for (Crew crew : shootingCrews) {
            if (!crew.isFree() || shootingQueue.isEmpty()) continue;
            Job job = shootingQueue.getFirst();
            if (job.repair()) {
                startOperation(crew, shootingQueue, "Q2", config.repairTicks(), Operation.REPAIR);
            } else {
                boolean accelerated = shootingQueue.size() > config.acceleratedShootingThreshold();
                shootings++;
                if (accelerated) acceleratedShootings++;
                int duration = accelerated ? config.acceleratedShootingTicks() : regularShootingTicks(job.category());
                Operation operation = accelerated ? Operation.ACCELERATED_SHOOTING : Operation.SHOOTING;
                startOperation(crew, shootingQueue, "Q2", duration, operation);
            }
        }
    }

    private int regularShootingTicks(MaterialCategory category) {
        return stochastic == null ? config.timing(category).shootingTicks() : stochastic.shooting(category);
    }

    /**
     * Извлекает головную заявку, учитывает завершённое ожидание и занимает группу.
     * Длительность фиксируется в момент старта и больше не пересчитывается.
     */
    private void startOperation(Crew crew, List<Job> queue, String source,
                                int durationTicks, Operation operation) {
        Job job = queue.removeFirst();
        queueVisits++;
        waitingTicks += tick - job.enteredTick();
        crew.assign(job, tick + durationTicks, operation);
        recordTransition(job, source, crew.name(),
            crew.name() + " · " + operation.label() + " на " + SimulationConfig.hours(durationTicks) + " ч");
    }

    private void recordTransition(Job job, String from, String to, String message) {
        transitions.add(new StudioSnapshot.Transition(job.id(), from, to));
        events.add(job.description() + " · " + message);
    }

    /** Копирует очереди, группы, события и статистику без доступа к изменяемому состоянию. */
    public StudioSnapshot snapshot() {
        var statistics = new StudioSnapshot.Statistics(arrived, completed, checks, defects,
            preparations, temporaryPreparations, shootings, acceleratedShootings, queueVisits, waitingTicks);
        return new StudioSnapshot(tick, preparationQueue, shootingQueue,
            preparationCrews.stream().map(crew -> crew.snapshot(tick)).toList(),
            shootingCrews.stream().map(crew -> crew.snapshot(tick)).toList(),
            statistics, transitions, events);
    }
}
