package ru.studio.model;

import java.util.List;

/** Неизменяемый снимок модели после всех действий текущего такта. */
public record StudioSnapshot(
        int tick,
        List<Job> preparationQueue,
        List<Job> shootingQueue,
        List<CrewState> preparationCrews,
        List<CrewState> shootingCrews,
        Statistics statistics,
        List<Transition> transitions,
        List<String> events) {

    public StudioSnapshot {
        preparationQueue = List.copyOf(preparationQueue);
        shootingQueue = List.copyOf(shootingQueue);
        preparationCrews = List.copyOf(preparationCrews);
        shootingCrews = List.copyOf(shootingCrews);
        transitions = List.copyOf(transitions);
        events = List.copyOf(events);
    }

    /**
     * Строит кадр для более позднего такта до ближайшего события.
     * Очереди и статистика сохраняются, у занятых групп уменьшается остаток времени,
     * список событий и переходов пуст. Состояние самой модели не меняется.
     */
    public StudioSnapshot atIdleTick(int sampleTick) {
        int elapsed = sampleTick - tick;
        return new StudioSnapshot(sampleTick, preparationQueue, shootingQueue,
            preparationCrews.stream().map(crew -> crew.afterIdleTicks(elapsed)).toList(),
            shootingCrews.stream().map(crew -> crew.afterIdleTicks(elapsed)).toList(),
            statistics, List.of(), List.of());
    }

    public record CrewState(String name, Job job, Operation operation, int remainingTicks) {
        private CrewState afterIdleTicks(int elapsed) {
            return job == null ? this : new CrewState(name, job, operation, remainingTicks - elapsed);
        }
    }
    public record Transition(int job, String from, String to) {}

    public record Statistics(int arrived, int completed, int checks, int defects,
                             int preparations, int temporaryPreparations,
                             int shootings, int acceleratedShootings,
                             int queueVisits, long waitingTicks) {
        public double temporaryShare() { return ratio(temporaryPreparations, preparations); }
        public double acceleratedShare() { return ratio(acceleratedShootings, shootings); }

        /** Среднее по завершённым ожиданиям, включая нулевые и повторные входы в Q2. */
        public double averageWaitingHours() { return ratio(waitingTicks, queueVisits) / 2; }

        private static double ratio(long count, int total) {
            return total == 0 ? 0 : (double) count / total;
        }
    }
}
