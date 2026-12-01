package quarry.experiment;

import java.util.EnumMap;
import java.util.Map;

import quarry.model.QuarryConfig;

public final class ReplicationPlanner {

    public static final double CONFIDENCE = 0.95;
    public static final int STANDARD_REPLICATIONS = 20;

    public record Plan(int pilotRuns, Map<Response, Double> mean, Map<Response, Double> deviation,
                       Map<Response, Integer> required) {

        public int replications() {
            int max = STANDARD_REPLICATIONS;
            for (int value : required.values()) {
                max = Math.max(max, value);
            }
            return max;
        }
    }

    private ReplicationPlanner() {
    }

    public static Plan plan(QuarryConfig config, double horizon, double warmUp, int pilotRuns, long seedBase) {
        Replications pilot = Replications.run(config, horizon, warmUp, pilotRuns, seedBase);
        Map<Response, Double> mean = new EnumMap<>(Response.class);
        Map<Response, Double> deviation = new EnumMap<>(Response.class);
        Map<Response, Integer> required = new EnumMap<>(Response.class);
        for (Response response : Response.values()) {
            double s = pilot.deviation(response);
            mean.put(response, pilot.mean(response));
            deviation.put(response, s);
            required.put(response, Stats.chebyshevReplications(s, response.accuracy(), CONFIDENCE));
        }
        return new Plan(pilotRuns, mean, deviation, required);
    }
}
