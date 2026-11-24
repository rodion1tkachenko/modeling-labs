package ru.studio.model;

/** Заявка сохраняет номер и категорию при повторной постановке в очередь. */
public record Job(int id, MaterialCategory category, boolean repair, int enteredTick) {
    /**
     * Возвращает состояние той же заявки при входе в другую очередь.
     * Время входа обновляется для FIFO и измерения нового ожидания.
     */
    public Job enterQueue(int tick, boolean needsRepair) {
        return new Job(id, category, needsRepair, tick);
    }

    public String description() {
        return "№" + id + " · " + category.label();
    }
}
