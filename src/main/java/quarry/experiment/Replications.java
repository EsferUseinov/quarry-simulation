package quarry.experiment;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import quarry.model.QuarryConfig;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.RunSettings;

public final class Replications {

    private final List<QuarryResult> results;

    private Replications(List<QuarryResult> results) {
        this.results = results;
    }

    public static Replications run(QuarryConfig config, double horizon, double warmUp, int count, long seedBase) {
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

    public double mean(Response response) {
        return Stats.mean(values(response));
    }

    public double deviation(Response response) {
        return Stats.sampleDeviation(values(response));
    }

    public Map<Response, Double> means() {
        Map<Response, Double> means = new EnumMap<>(Response.class);
        for (Response response : Response.values()) {
            means.put(response, mean(response));
        }
        return means;
    }

    public List<QuarryResult> results() {
        return results;
    }

    public int size() {
        return results.size();
    }
}
