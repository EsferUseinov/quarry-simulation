package quarry.experiment;

import java.util.List;

import quarry.model.QuarryConfig;

public final class ReplicationPlanner {

    public static final double CONFIDENCE = 0.95;
    public static final int STANDARD_REPLICATIONS = 20;

    public record Plan(int pilotRuns, List<Measure> measures, double[] mean, double[] deviation, int[] required) {

        public int replications() {
            int max = STANDARD_REPLICATIONS;
            for (int value : required) {
                max = Math.max(max, value);
            }
            return max;
        }
    }

    private ReplicationPlanner() {
    }

    public static Plan plan(QuarryConfig config, double horizon, double warmUp, int pilotRuns, long seedBase) {
        Replications pilot = Replications.run(config, horizon, warmUp, pilotRuns, seedBase);
        List<Measure> measures = Measure.targets(config.excavators());
        double[] mean = new double[measures.size()];
        double[] deviation = new double[measures.size()];
        int[] required = new int[measures.size()];
        for (int m = 0; m < measures.size(); m++) {
            double[] values = pilot.values(measures.get(m));
            mean[m] = Stats.mean(values);
            deviation[m] = Stats.sampleDeviation(values);
            required[m] = Stats.chebyshevReplications(deviation[m], measures.get(m).accuracy(), CONFIDENCE);
        }
        return new Plan(pilotRuns, measures, mean, deviation, required);
    }
}
