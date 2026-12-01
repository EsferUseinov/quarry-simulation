package quarry.experiment;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import quarry.model.QuarryConfig;
import quarry.sim.QuarryModel;
import quarry.sim.QuarryResult;
import quarry.sim.QuarryResult.TracePoint;
import quarry.sim.RunSettings;

public final class TransientAnalysis {

    public record Result(double[] times, List<List<QuarryResult>> runs, Map<Response, double[]> stableFrom) {

        public double stableFrom(Response response) {
            double max = 0;
            for (double value : stableFrom.get(response)) {
                if (Double.isNaN(value)) {
                    return Double.NaN;
                }
                max = Math.max(max, value);
            }
            return max;
        }

        public double transientPeriod() {
            double max = 0;
            for (Response response : Response.values()) {
                max = Math.max(max, stableFrom(response));
            }
            return max;
        }

        public List<String> csv() {
            List<String> lines = new ArrayList<>();
            StringBuilder header = new StringBuilder("time,run");
            for (Response response : Response.values()) {
                header.append(',').append(response.column());
            }
            lines.add(header.toString());
            for (int r = 0; r < runs.size(); r++) {
                for (int k = 0; k < times.length; k++) {
                    StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "%.1f,%d", times[k], r + 1));
                    for (Response response : Response.values()) {
                        line.append(String.format(Locale.ROOT, ",%.6f", response.of(runs.get(r).get(k))));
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
        Map<Response, double[]> stableFrom = new EnumMap<>(Response.class);
        for (Response response : Response.values()) {
            double[] perRun = new double[runCount];
            for (int r = 0; r < runCount; r++) {
                perRun[r] = stableFrom(runs.get(r), times, response);
            }
            stableFrom.put(response, perRun);
        }
        return new Result(times, runs, stableFrom);
    }

    private static double stableFrom(List<QuarryResult> run, double[] times, Response response) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        int first = -1;
        for (int k = times.length - 1; k >= 0; k--) {
            double value = response.of(run.get(k));
            min = Math.min(min, value);
            max = Math.max(max, value);
            if (max - min >= response.accuracy()) {
                break;
            }
            first = k;
        }
        return first < 0 || first == times.length - 1 ? Double.NaN : times[first];
    }
}
