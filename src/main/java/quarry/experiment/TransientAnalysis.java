package quarry.experiment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import quarry.model.QuarryConfig;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.QuarryResult.TracePoint;
import quarry.sim.RunSettings;

public final class TransientAnalysis {

    public record Result(List<Measure> measures, double[] times, List<List<QuarryResult>> runs, double[] stableFrom,
                         double[] finalSpread) {

        public double transientPeriod() {
            double max = 0;
            for (double value : stableFrom) {
                if (Double.isNaN(value)) {
                    return Double.NaN;
                }
                max = Math.max(max, value);
            }
            return max;
        }

        public List<String> csv() {
            List<String> lines = new ArrayList<>();
            StringBuilder header = new StringBuilder("time,run");
            for (Measure measure : measures) {
                header.append(',').append(measure.column());
            }
            lines.add(header.toString());
            for (int r = 0; r < runs.size(); r++) {
                for (int k = 0; k < times.length; k++) {
                    StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "%.1f,%d", times[k], r + 1));
                    for (Measure measure : measures) {
                        line.append(String.format(Locale.ROOT, ",%.6f", measure.of(runs.get(r).get(k))));
                    }
                    lines.add(line.toString());
                }
            }
            return lines;
        }
    }

    private TransientAnalysis() {
    }

    public static Result analyze(QuarryConfig config, int runCount, double horizon, double interval, long seedBase) {
        if (runCount < 4) {
            throw new IllegalArgumentException("At least 4 runs are required");
        }
        List<List<QuarryResult>> runs = new ArrayList<>();
        double[] times = null;
        for (int r = 0; r < runCount; r++) {
            RunSettings settings = RunSettings.of(horizon, 0, seedBase + r).withTrace(interval);
            List<TracePoint> trace = new QuarryModel(config, settings).go().trace();
            if (times == null) {
                times = trace.stream().mapToDouble(TracePoint::time).toArray();
            }
            runs.add(trace.stream().map(TracePoint::snapshot).toList());
        }
        List<Measure> measures = Measure.targets(config.excavators());
        double[] stableFrom = new double[measures.size()];
        double[] finalSpread = new double[measures.size()];
        for (int m = 0; m < measures.size(); m++) {
            stableFrom[m] = stableFrom(runs, times, measures.get(m));
            finalSpread[m] = spread(runs, times.length - 1, measures.get(m));
        }
        return new Result(measures, times, runs, stableFrom, finalSpread);
    }

    private static double stableFrom(List<List<QuarryResult>> runs, double[] times, Measure measure) {
        int first = -1;
        for (int k = times.length - 1; k >= 0; k--) {
            if (spread(runs, k, measure) >= measure.accuracy()) {
                break;
            }
            first = k;
        }
        return first < 0 || first == times.length - 1 ? Double.NaN : times[first];
    }

    private static double spread(List<List<QuarryResult>> runs, int k, Measure measure) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (List<QuarryResult> run : runs) {
            double value = measure.of(run.get(k));
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        return max - min;
    }
}
