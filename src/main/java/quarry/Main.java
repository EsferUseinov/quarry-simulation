package quarry;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import quarry.experiment.ExperimentCommands;
import quarry.model.QuarryConfig;
import quarry.model.QueueDiscipline;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.RunSettings;

public final class Main {

    private static final List<String> MODEL_OPTIONS = List.of("trucks20", "trucks50", "discipline", "load-factor",
            "travel-factor", "unload-factor");
    private static final List<String> SERIES_OPTIONS = List.of("reps", "horizon", "warmup", "seed", "out");
    private static final Map<String, List<String>> COMMAND_OPTIONS = Map.ofEntries(
            Map.entry("run", List.of("horizon", "warmup", "seed")),
            Map.entry("protocol", List.of("horizon", "seed")),
            Map.entry("benchmark", List.of("horizon", "warmups", "repeats", "out")),
            Map.entry("transient", List.of("runs", "horizon", "interval", "seed", "out")),
            Map.entry("replications", List.of("pilot", "horizon", "warmup", "seed", "out")),
            Map.entry("estimate", SERIES_OPTIONS),
            Map.entry("verify", List.of("horizon", "warmup", "seed", "out")),
            Map.entry("factorial", SERIES_OPTIONS),
            Map.entry("anova-fleet", SERIES_OPTIONS),
            Map.entry("anova-discipline", SERIES_OPTIONS),
            Map.entry("experiment", List.of("horizon", "interval", "seed", "out")));

    private Main() {
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        String command = args.length > 0 ? args[0] : "run";
        Map<String, String> options = parseOptions(args);
        requireKnownOptions(command, options);
        QuarryConfig config = config(options);
        switch (command) {
            case "run" -> run(config, options);
            case "protocol" -> protocol(config, options);
            case "benchmark" -> experiments(options).benchmark(config, number(options, "horizon", 200_000),
                    (int) number(options, "warmups", 5), (int) number(options, "repeats", 30));
            case "transient" -> experiments(options).transientPeriod(config, (int) number(options, "runs", 4),
                    number(options, "horizon", 3_000_000), number(options, "interval", 10_000),
                    (long) number(options, "seed", 1));
            case "replications" -> experiments(options).replications(config,
                    number(options, "horizon", 2_060_000), number(options, "warmup", 1_030_000),
                    (int) number(options, "pilot", 20),
                    (long) number(options, "seed", 1));
            case "estimate" -> experiments(options).estimate(config, (int) number(options, "reps", 20),
                    number(options, "horizon", 2_060_000), number(options, "warmup", 1_030_000),
                    (long) number(options, "seed", 1));
            case "verify" -> experiments(options).verification(config,
                    number(options, "horizon", 2_060_000), number(options, "warmup", 1_030_000),
                    (long) number(options, "seed", 1));
            case "factorial" -> experiments(options).factorial(config, (int) number(options, "reps", 20),
                    number(options, "horizon", 2_060_000), number(options, "warmup", 1_030_000),
                    (long) number(options, "seed", 1));
            case "anova-fleet" -> experiments(options).fleetAnova(config, (int) number(options, "reps", 20),
                    number(options, "horizon", 2_060_000), number(options, "warmup", 1_030_000),
                    (long) number(options, "seed", 1));
            case "anova-discipline" -> experiments(options).disciplineAnova(config, (int) number(options, "reps", 20),
                    number(options, "horizon", 2_060_000), number(options, "warmup", 1_030_000),
                    (long) number(options, "seed", 1));
            case "experiment" -> experiments(options).all(config, number(options, "horizon", 3_000_000),
                    number(options, "interval", 10_000), (long) number(options, "seed", 1));
            default -> {
                System.err.println("Unknown command: " + command);
                System.err.println("Commands: run, protocol, benchmark, transient, replications, estimate, verify, factorial, anova-fleet, anova-discipline, experiment");
                System.exit(2);
            }
        }
    }

    private static ExperimentCommands experiments(Map<String, String> options) {
        return new ExperimentCommands(Path.of(options.getOrDefault("out", "results")));
    }

    private static void run(QuarryConfig config, Map<String, String> options) {
        double horizon = number(options, "horizon", 100_000);
        double warmUp = number(options, "warmup", 1_000);
        long seed = (long) number(options, "seed", 1);
        QuarryResult result = new QuarryModel(config, RunSettings.of(horizon, warmUp, seed)).go();
        print(config, result);
    }

    private static void protocol(QuarryConfig config, Map<String, String> options) {
        double horizon = number(options, "horizon", 60);
        long seed = (long) number(options, "seed", 1);
        RunSettings settings = RunSettings.of(horizon, 0, seed).withProtocol(System.out::println);
        QuarryResult result = new QuarryModel(config, settings).go();
        print(config, result);
    }

    private static void print(QuarryConfig config, QuarryResult result) {
        System.out.println("Configuration: " + config.describe());
        System.out.printf("Observed time: %.1f min, events: %d%n", result.observedTime(), result.events());
        for (int e = 0; e < result.trucksAtExcavator().length; e++) {
            System.out.printf("Excavator %d: mean trucks %.4f, utilization %.4f%n", e + 1,
                    result.trucksAtExcavator()[e], result.excavatorUtilization()[e]);
        }
        System.out.printf("Crusher:     mean trucks %.4f, utilization %.4f%n", result.trucksAtCrusher(),
                result.crusherUtilization());
        System.out.printf("Throughput: %.2f t/h; unloads 20 t: %d, 50 t: %d%n", result.throughputTonsPerHour(),
                result.unloads20(), result.unloads50());
        System.out.printf("Mean wait at crusher: 20 t %.3f min, 50 t %.3f min%n", result.meanCrusherWait20(),
                result.meanCrusherWait50());
    }

    private static QuarryConfig config(Map<String, String> options) {
        QuarryConfig config = QuarryConfig.BASE;
        if (options.containsKey("trucks20") || options.containsKey("trucks50")) {
            config = config.withFleet((int) number(options, "trucks20", 1), (int) number(options, "trucks50", 1));
        }
        if (options.containsKey("discipline")) {
            config = config.withDiscipline(QueueDiscipline.valueOf(options.get("discipline").toUpperCase()));
        }
        if (options.containsKey("unload-factor")) {
            config = config.withUnloadFactor(number(options, "unload-factor", 1));
        }
        if (options.containsKey("load-factor")) {
            config = config.withLoadFactor(number(options, "load-factor", 1));
        }
        if (options.containsKey("travel-factor")) {
            config = config.withTravelFactor(number(options, "travel-factor", 1));
        }
        return config;
    }

    private static void requireKnownOptions(String command, Map<String, String> options) {
        List<String> commandOptions = COMMAND_OPTIONS.get(command);
        if (commandOptions == null) {
            return;
        }
        Set<String> allowed = new TreeSet<>(commandOptions);
        allowed.addAll(MODEL_OPTIONS);
        if (command.equals("benchmark")) {
            allowed.remove("discipline");
        }
        for (String name : options.keySet()) {
            if (!allowed.contains(name)) {
                System.err.println("Unknown option --" + name + " for command " + command);
                System.err.println("Allowed options: --" + String.join(", --", allowed));
                System.exit(2);
            }
        }
    }

    private static Map<String, String> parseOptions(String[] args) {
        Map<String, String> options = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("Expected --name value pairs, got: " + args[i]);
            }
            options.put(args[i].substring(2), args[++i]);
        }
        return options;
    }

    private static double number(Map<String, String> options, String name, double fallback) {
        return options.containsKey(name) ? Double.parseDouble(options.get(name)) : fallback;
    }
}
