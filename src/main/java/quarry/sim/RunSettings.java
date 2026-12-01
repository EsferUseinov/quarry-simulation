package quarry.sim;

import java.util.function.Consumer;

public record RunSettings(double horizon, double warmUp, long seed, double traceInterval, Consumer<String> protocol) {

    public RunSettings {
        if (horizon <= 0 || warmUp < 0 || warmUp >= horizon || traceInterval < 0) {
            throw new IllegalArgumentException("Invalid run settings");
        }
    }

    public static RunSettings of(double horizon, double warmUp, long seed) {
        return new RunSettings(horizon, warmUp, seed, 0, null);
    }

    public RunSettings withTrace(double interval) {
        return new RunSettings(horizon, warmUp, seed, interval, protocol);
    }

    public RunSettings withProtocol(Consumer<String> sink) {
        return new RunSettings(horizon, warmUp, seed, traceInterval, sink);
    }
}
