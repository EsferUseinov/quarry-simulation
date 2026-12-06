package quarry.experiment;

import java.util.ArrayList;
import java.util.List;

import quarry.model.QuarryConfig;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.RunSettings;

public final class Replications {

    public static final long SEED_STRIDE = 1_000;

    private final List<QuarryResult> results;

    private Replications(List<QuarryResult> results) {
        this.results = results;
    }

    public static Replications run(QuarryConfig config, double horizon, double warmUp, int count, long seedBase) {
        if (count > SEED_STRIDE) {
            throw new IllegalArgumentException("At most " + SEED_STRIDE + " runs per experiment are supported");
        }
        List<QuarryResult> results = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            results.add(new QuarryModel(config, RunSettings.of(horizon, warmUp, seedBase + i)).go());
        }
        return new Replications(results);
    }

    public double[] values(Response response) {
        double[] values = new double[results.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = response.of(results.get(i));
        }
        return values;
    }

    public double[] values(Measure measure) {
        double[] values = new double[results.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = measure.of(results.get(i));
        }
        return values;
    }

    public double mean(Response response) {
        return Stats.mean(values(response));
    }

    public double deviation(Response response) {
        return Stats.sampleDeviation(values(response));
    }

    public List<QuarryResult> results() {
        return results;
    }
}
