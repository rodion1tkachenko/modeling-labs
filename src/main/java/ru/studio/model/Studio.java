package ru.studio.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Модель киностудии. Один экземпляр обслуживает один эксперимент. */
public final class Studio {
    // Порядок типов задаёт очередность обработки событий одного такта.
    private enum EventType { PREPARATION_FINISHED, SHOOTING_FINISHED, ARRIVAL }
    private record ScheduledEvent(int tick, EventType type, int index) {}

    private final SimulationConfig config;
    private final Lab2Timings stochastic;
    private final int[] nextArrivals = new int[MaterialCategory.values().length];
    private final PriorityQueue<ScheduledEvent> calendar = new PriorityQueue<>(
        Comparator.comparingInt(ScheduledEvent::tick)
            .thenComparing(ScheduledEvent::type)
            .thenComparingInt(ScheduledEvent::index));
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
        beginTick(tick + 1);
        if (stochastic != null) {
            if (!calendar.isEmpty() && calendar.element().tick() == tick) processScheduledEvents();
            return;
        }
        finishPreparation();
        finishShootingAndRepairs();
        acceptArrivals();
        assignWaitingJobs();
    }

    /**
     * В ЛР № 2 переносит модельное время к ближайшему событию.
     * Когда календарь пуст или ближайшее событие за горизонтом, возвращает false
     * и оставляет состояние в моменте последнего обработанного события.
     */
    public boolean advanceToNextEvent() {
        ScheduledEvent next = calendar.peek();
        if (next == null || next.tick() > config.durationTicks()) return false;
        beginTick(next.tick());
        processScheduledEvents();
        return true;
    }

    private void beginTick(int targetTick) {
        tick = targetTick;
        events.clear();
        transitions.clear();
    }

    /**
     * Выполняет все записи одного времени. Сначала завершается подготовка,
     * затем съёмка и исправления в порядке групп, потом идут поступления
     * в порядке категорий. Заявки выдаются группам после всей пачки событий.
     */
    private void processScheduledEvents() {
        while (!calendar.isEmpty() && calendar.element().tick() == tick) {
            ScheduledEvent event = calendar.remove();
            switch (event.type()) {
                case PREPARATION_FINISHED -> completePreparation(preparationCrews.get(event.index()));
                case SHOOTING_FINISHED -> completeShootingOrRepair(shootingCrews.get(event.index()));
                case ARRIVAL -> acceptArrival(MaterialCategory.values()[event.index()]);
            }
        }
        assignWaitingJobs();
    }

    private void assignWaitingJobs() {
        sortShootingQueue();
        assignPreparationCrews();
        assignShootingCrews();
    }

    /** Освобождает завершившие подготовку группы и передаёт их заявки в Q2. */
    private void finishPreparation() {
        for (Crew crew : preparationCrews) {
            if (crew.finishesAt(tick)) completePreparation(crew);
        }
    }

    private void completePreparation(Crew crew) {
        Job job = crew.release();
        shootingQueue.add(job.enterQueue(tick, false));
        recordTransition(job, crew.name(), "Q2", crew.name() + " завершила подготовку → Q2");
    }

    /**
     * Освобождает съёмочные группы в порядке номеров. Первичный материал проверяется один раз.
     * Недочёты направляют ту же заявку в Q2, исправление сразу завершает обслуживание.
     */
    private void finishShootingAndRepairs() {
        for (Crew crew : shootingCrews) {
            if (crew.finishesAt(tick)) completeShootingOrRepair(crew);
        }
    }

    private void completeShootingOrRepair(Crew crew) {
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
            if (tick == nextArrivals[category.ordinal()]) acceptArrival(category);
        }
    }

    private void acceptArrival(MaterialCategory category) {
        Job job = new Job(++arrived, category, false, tick);
        preparationQueue.add(job);
        recordTransition(job, category.label(), "Q1", "Поступление → Q1");
        scheduleArrival(category);
    }

    /** Планирует первое или следующее поступление только для указанного потока. */
    private void scheduleArrival(MaterialCategory category) {
        if (stochastic == null) {
            nextArrivals[category.ordinal()] = tick + config.timing(category).arrivalIntervalTicks();
        } else {
            calendar.add(new ScheduledEvent(tick + stochastic.arrival(category), EventType.ARRIVAL, category.ordinal()));
        }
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
            startOperation(crew, index, preparationQueue, "Q1", duration, Operation.PREPARATION);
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
        for (int index = 0; index < shootingCrews.size(); index++) {
            Crew crew = shootingCrews.get(index);
            if (!crew.isFree() || shootingQueue.isEmpty()) continue;
            Job job = shootingQueue.getFirst();
            if (job.repair()) {
                startOperation(crew, index, shootingQueue, "Q2", config.repairTicks(), Operation.REPAIR);
            } else {
                boolean accelerated = shootingQueue.size() > config.acceleratedShootingThreshold();
                shootings++;
                if (accelerated) acceleratedShootings++;
                int duration = accelerated ? config.acceleratedShootingTicks() : regularShootingTicks(job.category());
                Operation operation = accelerated ? Operation.ACCELERATED_SHOOTING : Operation.SHOOTING;
                startOperation(crew, index, shootingQueue, "Q2", duration, operation);
            }
        }
    }

    private int regularShootingTicks(MaterialCategory category) {
        return stochastic == null ? config.timing(category).shootingTicks() : stochastic.shooting(category);
    }

    /**
     * Извлекает головную заявку, учитывает завершённое ожидание и занимает группу.
     * Длительность фиксируется в момент старта. В ЛР № 2 завершение сразу заносится в календарь.
     */
    private void startOperation(Crew crew, int crewIndex, List<Job> queue, String source,
                                int durationTicks, Operation operation) {
        Job job = queue.removeFirst();
        queueVisits++;
        waitingTicks += tick - job.enteredTick();
        int completionTick = tick + durationTicks;
        crew.assign(job, completionTick, operation);
        if (stochastic != null) {
            EventType type = operation == Operation.PREPARATION
                ? EventType.PREPARATION_FINISHED : EventType.SHOOTING_FINISHED;
            calendar.add(new ScheduledEvent(completionTick, type, crewIndex));
        }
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
