package quarry.experiment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import quarry.model.QuarryConfig;
import quarry.model.QueueDiscipline;
import quarry.sim.LibraryModelRunner;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.RunSettings;

public final class Benchmark {

    private static final String[] MEASURES = {"N_exc", "U_exc", "N_cr", "U_cr"};

    private record Variant(String name, QueueDiscipline discipline, boolean library) {
    }

    private Benchmark() {
    }

    public static List<String> run(QuarryConfig base, double horizon, int warmUpRounds, int rounds) {
        List<Variant> variants = List.of(
                new Variant("library go(), priority", QueueDiscipline.PRIORITY, true),
                new Variant("own loop, priority", QueueDiscipline.PRIORITY, false),
                new Variant("library go(), random", QueueDiscipline.RANDOM, true),
                new Variant("own loop, random", QueueDiscipline.RANDOM, false));
        int v = variants.size();
        for (int round = 0; round < warmUpRounds; round++) {
            for (Variant variant : variants) {
                runOnce(base, variant, horizon, round);
            }
        }
        double[][] millis = new double[v][rounds];
        double[][] sums = new double[v][MEASURES.length];
        long[] events = new long[v];
        for (int round = 0; round < rounds; round++) {
            for (int k = 0; k < v; k++) {
                int j = (round + k) % v;
                long start = System.nanoTime();
                Outcome outcome = runOnce(base, variants.get(j), horizon, 1_000 + round);
                millis[j][round] = (System.nanoTime() - start) / 1e6;
                events[j] += outcome.events();
                for (int m = 0; m < MEASURES.length; m++) {
                    sums[j][m] += outcome.values()[m];
                }
            }
        }
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "Speed benchmark: horizon %.0f min, %d warm-up rounds, %d measured rounds; every round runs all variants in rotating order",
                horizon, warmUpRounds, rounds));
        lines.add(String.format(Locale.ROOT, "Java %s (%s), %s %s, %d logical processors",
                System.getProperty("java.version"), System.getProperty("java.vm.name"),
                System.getProperty("os.name"), System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors()));
        lines.add("Events per run of the library are taken from the own loop with the same rule, because the library does not count events");
        lines.add("");
        lines.add(String.format(Locale.ROOT, "%-24s %12s %12s %12s %12s %14s", "variant", "events/run",
                "median, ms", "min, ms", "max, ms", "median ns/ev"));
        double[] median = new double[v];
        for (int j = 0; j < v; j++) {
            Variant variant = variants.get(j);
            double[] sorted = millis[j].clone();
            Arrays.sort(sorted);
            median[j] = median(sorted);
            double eventsPerRun = (double) events[variant.library() ? j + 1 : j] / rounds;
            lines.add(String.format(Locale.ROOT, "%-24s %12.0f %12.2f %12.2f %12.2f %14.1f", variant.name(),
                    eventsPerRun, median[j], sorted[0], sorted[sorted.length - 1],
                    median[j] * 1e6 / eventsPerRun));
        }
        lines.add("");
        lines.add(String.format(Locale.ROOT, "Speed-up of the own loop (median library time / median own time): priority %.2f, random %.2f",
                median[0] / median[1], median[2] / median[3]));
        lines.add(String.format(Locale.ROOT, "Cost of the priority rule in the own loop (median priority / median random): %.3f",
                median[1] / median[3]));
        lines.add("");
        lines.add(String.format(Locale.ROOT, "%-24s %10s %10s %10s %10s", "mean over rounds", MEASURES[0], MEASURES[1],
                MEASURES[2], MEASURES[3]));
        for (int j = 0; j < v; j++) {
            lines.add(String.format(Locale.ROOT, "%-24s %10.4f %10.4f %10.4f %10.4f", variants.get(j).name(),
                    sums[j][0] / rounds, sums[j][1] / rounds, sums[j][2] / rounds, sums[j][3] / rounds));
        }
        return lines;
    }

    private record Outcome(long events, double[] values) {
    }

    private static Outcome runOnce(QuarryConfig base, Variant variant, double horizon, long seed) {
        QuarryConfig config = base.withDiscipline(variant.discipline());
        if (variant.library()) {
            LibraryModelRunner.LibraryResult r = LibraryModelRunner.run(config, horizon);
            return new Outcome(0, new double[]{mean(r.trucksAtExcavator()), mean(r.excavatorUtilization()),
                    r.trucksAtCrusher(), r.crusherUtilization()});
        }
        QuarryResult r = new QuarryModel(config, RunSettings.of(horizon, 0, seed)).go();
        return new Outcome(r.events(), new double[]{r.meanTrucksAtExcavator(), r.meanExcavatorUtilization(),
                r.trucksAtCrusher(), r.crusherUtilization()});
    }

    private static double median(double[] sorted) {
        int n = sorted.length;
        return n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2;
    }

    private static double mean(double[] values) {
        double sum = 0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }
}
