package quarry.experiment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import quarry.model.QuarryConfig;
import quarry.model.QueueDiscipline;
import quarry.model.TruckSpec;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.RunSettings;

public final class ExperimentCommands {

    public static final List<FactorialExperiment.Factor> CONTINUOUS_FACTORS = List.of(
            new FactorialExperiment.Factor("unload time factor", 0.95, 1.05, QuarryConfig::withUnloadFactor),
            new FactorialExperiment.Factor("load time factor", 0.95, 1.05, QuarryConfig::withLoadFactor),
            new FactorialExperiment.Factor("travel and return time factor", 0.95, 1.05,
                    QuarryConfig::withTravelFactor));

    public static final long EXPERIMENT_SEED_STRIDE = 100_000;

    private final Path out;

    public ExperimentCommands(Path out) {
        this.out = out;
    }

    public double transientPeriod(QuarryConfig config, int runs, double horizon, double interval, long seed) {
        TransientAnalysis.Result result = TransientAnalysis.analyze(config, runs, horizon, interval, seed);
        List<String> report = new ArrayList<>();
        report.add(String.format(Locale.ROOT,
                "Run duration, criterion (3.1): %d runs, horizon %.0f min, step %.0f min; T is the moment after which the running means of all runs differ by less than epsilon",
                runs, horizon, interval));
        for (int m = 0; m < result.measures().size(); m++) {
            Measure measure = result.measures().get(m);
            report.add(String.format(Locale.ROOT, "%-24s epsilon %-6s T = %-10s spread at the end %.6f",
                    measure.column(), format(measure.accuracy()), formatTime(result.stableFrom()[m]),
                    result.finalSpread()[m]));
        }
        report.add("Run duration T = " + formatTime(result.transientPeriod()) + " min");
        write("transient.csv", result.csv());
        write("transient.txt", report);
        report.forEach(System.out::println);
        return result.transientPeriod();
    }

    public int replications(QuarryConfig config, double horizon, double warmUp, int pilot, long seed) {
        ReplicationPlanner.Plan plan = ReplicationPlanner.plan(config, horizon, warmUp, pilot, seed);
        List<String> report = new ArrayList<>();
        report.add(String.format(Locale.ROOT, "Number of runs, formula (3.5): pilot %d runs, horizon %.0f min, warm-up %.0f min, confidence %.2f",
                pilot, horizon, warmUp, ReplicationPlanner.CONFIDENCE));
        for (int m = 0; m < plan.measures().size(); m++) {
            Measure measure = plan.measures().get(m);
            report.add(String.format(Locale.ROOT, "%-24s mean %.5f  sigma %.6f  epsilon %-6s n = %d",
                    measure.column(), plan.mean()[m], plan.deviation()[m], format(measure.accuracy()),
                    plan.required()[m]));
        }
        report.add(String.format(Locale.ROOT, "Accepted number of runs n = %d (not less than %d, epsilon = sigma)",
                plan.replications(), ReplicationPlanner.STANDARD_REPLICATIONS));
        write("replications.txt", report);
        report.forEach(System.out::println);
        return plan.replications();
    }

    public void factorial(QuarryConfig config, int replications, double horizon, double warmUp, long seed) {
        FactorialExperiment.Result result = FactorialExperiment.run(config, CONTINUOUS_FACTORS, replications,
                horizon, warmUp, seed);
        List<String> report = result.report();
        write("factorial.txt", report);
        report.forEach(System.out::println);
    }

    public void fleetAnova(QuarryConfig config, int replications, double horizon, double warmUp, long seed) {
        anova("anova_fleet.txt", "fleet composition per excavator", List.of(
                new AlternativesAnova.Alternative("1 * 20 t + 1 * 50 t", config.withFleet(1, 1)),
                new AlternativesAnova.Alternative("0 * 20 t + 2 * 50 t", config.withFleet(0, 2)),
                new AlternativesAnova.Alternative("2 * 20 t + 0 * 50 t", config.withFleet(2, 0))),
                replications, horizon, warmUp, seed);
    }

    public void disciplineAnova(QuarryConfig config, int replications, double horizon, double warmUp, long seed) {
        anova("anova_discipline.txt", "crusher queue discipline", List.of(
                new AlternativesAnova.Alternative("capacity priority",
                        config.withDiscipline(QueueDiscipline.PRIORITY)),
                new AlternativesAnova.Alternative("no priority, equiprobable choice",
                        config.withDiscipline(QueueDiscipline.RANDOM))),
                replications, horizon, warmUp, seed);
    }

    public void estimate(QuarryConfig config, int replications, double horizon, double warmUp, long seed) {
        Replications runs = Replications.run(config, horizon, warmUp, replications, seed);
        List<String> report = new ArrayList<>();
        report.add("Configuration: " + config.describe());
        report.add(String.format(Locale.ROOT, "%d runs, run duration %.0f min, warm-up %.0f min; mean over runs and standard deviation sigma",
                replications, horizon, warmUp));
        for (int e = 0; e < config.excavators(); e++) {
            int index = e;
            double[] trucks = runs.results().stream().mapToDouble(r -> r.trucksAtExcavator()[index]).toArray();
            double[] utilization = runs.results().stream().mapToDouble(r -> r.excavatorUtilization()[index]).toArray();
            report.add(String.format(Locale.ROOT, "Excavator %d: mean trucks %.4f (sigma %.4f), utilization %.4f (sigma %.4f)",
                    e + 1, Stats.mean(trucks), Stats.sampleDeviation(trucks), Stats.mean(utilization),
                    Stats.sampleDeviation(utilization)));
        }
        report.add(String.format(Locale.ROOT, "Crusher: mean trucks %.4f (sigma %.4f), utilization %.4f (sigma %.4f)",
                runs.mean(Response.TRUCKS_AT_CRUSHER), runs.deviation(Response.TRUCKS_AT_CRUSHER),
                runs.mean(Response.CRUSHER_UTILIZATION), runs.deviation(Response.CRUSHER_UTILIZATION)));
        report.add(String.format(Locale.ROOT, "Throughput: %.2f t/h (sigma %.2f)", runs.mean(Response.THROUGHPUT),
                runs.deviation(Response.THROUGHPUT)));
        double[] wait20 = runs.results().stream().mapToDouble(QuarryResult::meanCrusherWait20).toArray();
        double[] wait50 = runs.results().stream().mapToDouble(QuarryResult::meanCrusherWait50).toArray();
        report.add(String.format(Locale.ROOT, "Mean wait at crusher: 20 t %.3f min (sigma %.3f), 50 t %.3f min (sigma %.3f)",
                Stats.mean(wait20), Stats.sampleDeviation(wait20), Stats.mean(wait50), Stats.sampleDeviation(wait50)));
        write("result.txt", report);
        report.forEach(System.out::println);
    }

    public void benchmark(QuarryConfig config, double horizon, int warmUpRounds, int rounds) {
        List<String> report = Benchmark.run(config, horizon, warmUpRounds, rounds);
        write("benchmark.txt", report);
        report.forEach(System.out::println);
    }

    public void verification(QuarryConfig config, double horizon, double warmUp, long seed) {
        List<String> report = new ArrayList<>();
        report.add(String.format(Locale.ROOT, "Verification: one run per row, horizon %.0f min, warm-up %.0f min, seed %d",
                horizon, warmUp, seed));
        report.add("Each row changes exactly one input of row 1; values are given as 20 t / 50 t");
        report.add(String.format(Locale.ROOT,
                "%-3s %-5s %-6s %-8s %-6s %-8s %-7s %-3s %-9s %-4s %8s %8s %8s %8s %8s %8s %-34s", "row", "trucks",
                "load", "travel", "unload", "return", "laws", "exc", "queue", "", "N_exc", "U_exc", "N_cr", "U_cr",
                "t_per_h", "total", "change"));
        TruckSpec t20 = config.base20();
        TruckSpec t50 = config.base50();
        String det = TruckSpec.DETERMINISTIC;
        List<Object[]> rows = List.of(
                new Object[]{"base (task values)", config},
                new Object[]{"load mean 20 t 5 to 10", config.withTrucks(t20.withLoadMean(10), t50)},
                new Object[]{"load mean 50 t 10 to 5", config.withTrucks(t20, t50.withLoadMean(5))},
                new Object[]{"travel time 20 t 2.5 to 10", config.withTrucks(t20.withTravelTime(10), t50)},
                new Object[]{"travel time 50 t 3 to 10", config.withTrucks(t20, t50.withTravelTime(10))},
                new Object[]{"unload mean 20 t 5 to 2.5", config.withTrucks(t20.withUnloadMean(2.5), t50)},
                new Object[]{"unload mean 50 t 4 to 8", config.withTrucks(t20, t50.withUnloadMean(8))},
                new Object[]{"return time 20 t 1.5 to 10", config.withTrucks(t20.withReturnTime(10), t50)},
                new Object[]{"return time 50 t 2 to 10", config.withTrucks(t20, t50.withReturnTime(10))},
                new Object[]{"load law exp to det", config.withTrucks(t20.withLoadLaw(det), t50.withLoadLaw(det))},
                new Object[]{"unload law exp to det",
                        config.withTrucks(t20.withUnloadLaw(det), t50.withUnloadLaw(det))},
                new Object[]{"20 t trucks per excavator 1 to 2", config.withFleet(2, 1)},
                new Object[]{"50 t trucks per excavator 1 to 2", config.withFleet(1, 2)},
                new Object[]{"20 t trucks per excavator 1 to 0", config.withFleet(0, 1)},
                new Object[]{"excavators 3 to 2", config.withExcavators(2)},
                new Object[]{"crusher queue priority to random", config.withDiscipline(QueueDiscipline.RANDOM)});
        List<QuarryResult> results = ParallelRuns.map(rows.size(),
                i -> new QuarryModel((QuarryConfig) rows.get(i)[1], RunSettings.of(horizon, warmUp, seed)).go());
        for (int i = 0; i < rows.size(); i++) {
            QuarryConfig c = (QuarryConfig) rows.get(i)[1];
            TruckSpec a = c.truck20();
            TruckSpec b = c.truck50();
            QuarryResult r = results.get(i);
            report.add(String.format(Locale.ROOT,
                    "%-3d %-6s %-6s %-8s %-6s %-8s %-7s %-3d %-14s %8.4f %8.4f %8.4f %8.4f %8.2f %8.4f %-34s", i + 1,
                    c.trucks20PerExcavator() + "/" + c.trucks50PerExcavator(),
                    format(a.loadMean()) + "/" + format(b.loadMean()),
                    format(a.travelTime()) + "/" + format(b.travelTime()),
                    format(a.unloadMean()) + "/" + format(b.unloadMean()),
                    format(a.returnTime()) + "/" + format(b.returnTime()),
                    a.loadLaw() + "/" + a.unloadLaw(), c.excavators(), c.crusherDiscipline(),
                    r.meanTrucksAtExcavator(), r.meanExcavatorUtilization(), r.trucksAtCrusher(),
                    r.crusherUtilization(), r.throughputTonsPerHour(), trucksInSystem(c, r), rows.get(i)[0]));
        }
        report.add("laws = load law / unload law; total = excavators * N_exc + N_cr + trucks travelling or returning, must equal the fleet size");
        write("verification.txt", report);
        report.forEach(System.out::println);
    }

    public void all(QuarryConfig config, double probeHorizon, double interval, long seed) {
        double transientPeriod = transientPeriod(config, 4, probeHorizon, interval, seed);
        if (Double.isNaN(transientPeriod)) {
            throw new IllegalStateException("Steady state is not reached within " + probeHorizon + " min");
        }
        double warmUp = Math.ceil(transientPeriod / 1000) * 1000;
        double horizon = 2 * warmUp;
        System.out.println();
        int n = replications(config, horizon, warmUp, ReplicationPlanner.STANDARD_REPLICATIONS,
                seed + EXPERIMENT_SEED_STRIDE);
        System.out.println();
        estimate(config, n, horizon, warmUp, seed + 2 * EXPERIMENT_SEED_STRIDE);
        System.out.println();
        verification(config, horizon, warmUp, seed + 3 * EXPERIMENT_SEED_STRIDE);
        System.out.println();
        factorial(config, n, horizon, warmUp, seed + 4 * EXPERIMENT_SEED_STRIDE);
        System.out.println();
        fleetAnova(config, n, horizon, warmUp, seed + 5 * EXPERIMENT_SEED_STRIDE);
        System.out.println();
        disciplineAnova(config, n, horizon, warmUp, seed + 6 * EXPERIMENT_SEED_STRIDE);
        write("settings.txt", List.of(String.format(Locale.ROOT,
                "Transient period %.0f min, warm-up (discarded) %.0f min, run duration %.0f min, runs per experiment %d",
                transientPeriod, warmUp, horizon, n)));
    }

    private void anova(String file, String factor, List<AlternativesAnova.Alternative> alternatives, int replications,
                       double horizon, double warmUp, long seed) {
        List<String> report = AlternativesAnova.run(factor, alternatives, replications, horizon, warmUp, seed)
                .report();
        write(file, report);
        report.forEach(System.out::println);
    }

    private static double trucksInSystem(QuarryConfig c, QuarryResult r) {
        double cycles20 = r.unloads20() / r.observedTime();
        double cycles50 = r.unloads50() / r.observedTime();
        TruckSpec t20 = c.truck20();
        TruckSpec t50 = c.truck50();
        double moving = cycles20 * (t20.travelTime() + t20.returnTime()) + cycles50 * (t50.travelTime() + t50.returnTime());
        return c.excavators() * r.meanTrucksAtExcavator() + r.trucksAtCrusher() + moving;
    }

    private static String formatTime(double value) {
        return Double.isNaN(value) ? "not reached" : String.format(Locale.ROOT, "%.0f", value);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private void write(String name, List<String> lines) {
        try {
            Files.createDirectories(out);
            Files.write(out.resolve(name), lines);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
