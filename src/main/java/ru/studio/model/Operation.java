package ru.studio.model;

/** Операция, которую группа выполняет над одной заявкой. */
public enum Operation {
    PREPARATION("Подготовка"), SHOOTING("Съёмка"),
    ACCELERATED_SHOOTING("Ускоренная съёмка"), REPAIR("Исправление");

    private final String label;

    Operation(String label) { this.label = label; }

    public String label() { return label; }
}
