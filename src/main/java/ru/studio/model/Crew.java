package ru.studio.model;

/** Изменяемое состояние исполнителя доступно только модели. */
final class Crew {
    private final String name;
    private Job job;
    private int completionTick;
    private Operation operation;

    Crew(String name) { this.name = name; }

    String name() { return name; }
    Job job() { return job; }
    Operation operation() { return operation; }
    boolean isFree() { return job == null; }
    boolean finishesAt(int tick) { return job != null && completionTick == tick; }

    void assign(Job job, int completionTick, Operation operation) {
        this.job = job;
        this.completionTick = completionTick;
        this.operation = operation;
    }

    Job release() {
        Job completed = job;
        job = null;
        return completed;
    }

    StudioSnapshot.CrewState snapshot(int tick) {
        return new StudioSnapshot.CrewState(name, job,
            job == null ? null : operation, job == null ? 0 : completionTick - tick);
    }
}
