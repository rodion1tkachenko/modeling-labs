package ru.studio.model;

/** Порядок категорий одновременно задаёт порядок поступлений при совпадении времени. */
public enum MaterialCategory {
    CLIPS("Ролики"), SHORT("Короткий метр"), MEDIUM("Средний метр"), FEATURE("Полный метр");

    private final String label;

    MaterialCategory(String label) { this.label = label; }

    public String label() { return label; }
}
