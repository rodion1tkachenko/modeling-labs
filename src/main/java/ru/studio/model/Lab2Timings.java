package ru.studio.model;

import java.util.EnumMap;
import java.util.SplittableRandom;

/** Источники случайных интервалов и длительностей варианта 30. */
public final class Lab2Timings {
    public enum Law { RAYLEIGH, NORMAL, LOGISTIC }

    public enum Variable {
        T11(Law.RAYLEIGH, 0, 8), T12(Law.RAYLEIGH, 0, 9.6),
        T13(Law.RAYLEIGH, 0, 11.2), T14(Law.RAYLEIGH, 0, 16),
        T2(Law.NORMAL, 14, 1),
        T31(Law.LOGISTIC, 14, 1), T32(Law.LOGISTIC, 16, 1),
        T33(Law.LOGISTIC, 20, 1), T34(Law.LOGISTIC, 40, 4);

        public final Law law;
        public final double location;
        public final double scale;

        Variable(Law law, double location, double scale) {
            this.law = law;
            this.location = location;
            this.scale = scale;
        }

        /** Возвращает исходную непрерывную величину, до перевода в модельные такты. */
        double sample(SplittableRandom random) {
            return switch (law) {
                case RAYLEIGH -> scale * Math.sqrt(-2 * Math.log1p(-random.nextDouble()));
                case NORMAL -> location + scale * random.nextGaussian();
                case LOGISTIC -> {
                    double u = 1 - random.nextDouble();
                    while (u == 1) u = 1 - random.nextDouble();
                    yield location + scale * (Math.log(u) - Math.log1p(-u));
                }
            };
        }
    }

    private static final Variable[] ARRIVALS = {Variable.T11, Variable.T12, Variable.T13, Variable.T14};
    private static final Variable[] SHOOTINGS = {Variable.T31, Variable.T32, Variable.T33, Variable.T34};
    private final EnumMap<Variable, SplittableRandom> streams = new EnumMap<>(Variable.class);

    /** Делит базовый seed на отдельные потоки в фиксированном порядке величин. */
    public Lab2Timings(int seed) {
        var root = new SplittableRandom(seed);
        for (Variable variable : Variable.values()) streams.put(variable, root.split());
    }

    public double sample(Variable variable) { return variable.sample(streams.get(variable)); }

    int arrival(MaterialCategory category) { return positiveTicks(ARRIVALS[category.ordinal()]); }

    int preparation() { return positiveTicks(Variable.T2); }

    int shooting(MaterialCategory category) { return positiveTicks(SHOOTINGS[category.ordinal()]); }

    /** Повторяет выборку при неположительном времени и приводит результат к шагу 0,5 ч. */
    private int positiveTicks(Variable variable) {
        double hours;
        do { hours = sample(variable); } while (hours <= 0);
        return (int) Math.max(1, Math.round(2 * hours));
    }
}
