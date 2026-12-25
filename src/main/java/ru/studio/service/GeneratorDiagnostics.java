package ru.studio.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.commons.math3.distribution.ChiSquaredDistribution;
import org.apache.commons.math3.distribution.LogisticDistribution;
import org.apache.commons.math3.distribution.NormalDistribution;
import org.apache.commons.math3.distribution.RealDistribution;
import org.apache.commons.math3.distribution.WeibullDistribution;
import ru.studio.model.Lab2Timings;
import ru.studio.model.Lab2Timings.Variable;

/** Сравнивает независимые от симуляции выборки генераторов с законами варианта. */
public final class GeneratorDiagnostics {
    private static final int SIZE = 4000;
    private static final int BINS = 20;
    private static final int DEGREES = BINS - 1;
    private static final double ALPHA = 0.05;

    public record Bar(double lower, double upper, int count, double density) {}
    public record Point(double hours, double density) {}
    public record Check(String variable, Lab2Timings.Law law, double location, double scale,
                        double mean, double deviation, double expectedMean, double expectedDeviation,
                        List<Bar> histogram, List<Point> curve, List<Integer> observed,
                        double expectedCount, double chiSquare, double critical, double pValue) {}
    public record Result(int seed, int sampleSize, int degrees, double alpha, List<Check> checks) {}

    /** Генерирует 4000 значений на величину отдельным экземпляром потоков. */
    public Result run(int seed) {
        var timings = new Lab2Timings(seed);
        var criterion = new ChiSquaredDistribution(DEGREES);
        double critical = criterion.inverseCumulativeProbability(1 - ALPHA);
        List<Check> checks = Arrays.stream(Variable.values())
            .map(variable -> check(variable, timings, criterion, critical)).toList();
        return new Result(seed, SIZE, DEGREES, ALPHA, checks);
    }

    private Check check(Variable variable, Lab2Timings timings, ChiSquaredDistribution criterion, double critical) {
        RealDistribution theory = theoreticalLaw(variable);
        double[] sample = new double[SIZE];
        for (int i = 0; i < SIZE; i++) sample[i] = timings.sample(variable);
        Arrays.sort(sample);
        double lower = sample[0];
        double upper = sample[SIZE - 1];
        double width = (upper - lower) / BINS;
        int[] counts = new int[BINS];
        for (double value : sample) counts[Math.min(BINS - 1, (int) ((value - lower) / width))]++;

        List<Bar> histogram = new ArrayList<>();
        for (int i = 0; i < BINS; i++) {
            histogram.add(new Bar(lower + i * width, lower + (i + 1) * width, counts[i], counts[i] / (SIZE * width)));
        }
        List<Point> curve = new ArrayList<>();
        for (int i = 0; i <= 80; i++) {
            double x = lower + (upper - lower) * i / 80;
            curve.add(new Point(x, theory.density(x)));
        }

        int[] observed = pearsonCounts(sample, theory);
        double expected = (double) SIZE / BINS;
        double chiSquare = Arrays.stream(observed).mapToDouble(n -> Math.pow(n - expected, 2) / expected).sum();
        double mean = Arrays.stream(sample).average().orElseThrow();
        double variance = Arrays.stream(sample).map(x -> Math.pow(x - mean, 2)).sum() / (SIZE - 1);
        // Для логистического закона СКО пропорционально масштабу s.
        double expectedDeviation = variable.law == Lab2Timings.Law.LOGISTIC
            ? Math.PI * variable.scale / Math.sqrt(3) : Math.sqrt(theory.getNumericalVariance());
        return new Check(variable.name().toLowerCase(java.util.Locale.ROOT), variable.law, variable.location,
            variable.scale, mean, Math.sqrt(variance), theory.getNumericalMean(), expectedDeviation,
            List.copyOf(histogram), List.copyOf(curve), Arrays.stream(observed).boxed().toList(), expected,
            chiSquare, critical, 1 - criterion.cumulativeProbability(chiSquare));
    }

    /** Делит теоретическое распределение на 20 равновероятных интервалов, включая оба хвоста. */
    private int[] pearsonCounts(double[] sorted, RealDistribution theory) {
        int[] counts = new int[BINS];
        int index = 0;
        for (int bin = 0; bin < BINS - 1; bin++) {
            double boundary = theory.inverseCumulativeProbability((bin + 1.0) / BINS);
            while (index < sorted.length && sorted[index] < boundary) {
                counts[bin]++;
                index++;
            }
        }
        counts[BINS - 1] = sorted.length - index;
        return counts;
    }

    private RealDistribution theoreticalLaw(Variable variable) {
        return switch (variable.law) {
            case RAYLEIGH -> new WeibullDistribution(2, Math.sqrt(2) * variable.scale);
            case NORMAL -> new NormalDistribution(variable.location, variable.scale);
            case LOGISTIC -> new LogisticDistribution(variable.location, variable.scale);
        };
    }
}
