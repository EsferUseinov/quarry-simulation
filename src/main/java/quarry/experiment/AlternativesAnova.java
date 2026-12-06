package quarry.experiment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.commons.math3.distribution.FDistribution;

import quarry.model.QuarryConfig;

public final class AlternativesAnova {

    public static final double ALPHA = 0.05;

    public record Alternative(String name, QuarryConfig config) {
    }

    public record Analysis(Response response, double[] levelMeans, double[] levelDeviations, double factorVariance,
                           double residualVariance, double f, double fCritical) {

        public boolean influences() {
            return f > fCritical;
        }
    }

    public record Result(String factor, List<Alternative> alternatives, int replications, List<Replications> cells,
                         List<Analysis> analyses) {

        public List<String> report() {
            List<String> lines = new ArrayList<>();
            lines.add(String.format(Locale.ROOT, "One-factor analysis of variance: %s, %d levels, %d runs per level, alpha = %.2f",
                    factor, alternatives.size(), replications, ALPHA));
            for (int j = 0; j < alternatives.size(); j++) {
                lines.add(String.format(Locale.ROOT, "Level %d: %s (%s)", j + 1, alternatives.get(j).name(),
                        alternatives.get(j).config().describe()));
            }
            for (Analysis a : analyses) {
                lines.add("");
                lines.add("Response: " + a.response().column());
                for (int j = 0; j < alternatives.size(); j++) {
                    lines.add(String.format(Locale.ROOT, "  level %d: mean %.5f, standard deviation %.6f", j + 1,
                            a.levelMeans()[j], a.levelDeviations()[j]));
                }
                lines.add(String.format(Locale.ROOT, "  D_factor = %.6g, D_residual = %.6g, F = %.3f, F_crit = %.3f, %s",
                        a.factorVariance(), a.residualVariance(), a.f(), a.fCritical(),
                        a.influences() ? "factor influences the response" : "factor does not influence the response"));
            }
            return lines;
        }
    }

    private AlternativesAnova() {
    }

    public static Result run(String factor, List<Alternative> alternatives, int replications, double horizon,
                             double warmUp, long seedBase) {
        List<Replications> cells = new ArrayList<>();
        for (int j = 0; j < alternatives.size(); j++) {
            cells.add(Replications.run(alternatives.get(j).config(), horizon, warmUp, replications,
                    seedBase + j * Replications.SEED_STRIDE));
        }
        List<Analysis> analyses = new ArrayList<>();
        for (Response response : Response.values()) {
            analyses.add(analyze(response, cells, replications));
        }
        return new Result(factor, alternatives, replications, cells, analyses);
    }

    private static Analysis analyze(Response response, List<Replications> cells, int n) {
        int a = cells.size();
        double[] means = new double[a];
        double[] deviations = new double[a];
        double grand = 0;
        double residualSum = 0;
        for (int j = 0; j < a; j++) {
            double[] values = cells.get(j).values(response);
            means[j] = Stats.mean(values);
            deviations[j] = Stats.sampleDeviation(values);
            grand += means[j];
            for (double value : values) {
                residualSum += (value - means[j]) * (value - means[j]);
            }
        }
        grand /= a;
        double factorSum = 0;
        for (double mean : means) {
            factorSum += n * (mean - grand) * (mean - grand);
        }
        int factorDf = a - 1;
        int residualDf = a * (n - 1);
        double factorVariance = factorSum / factorDf;
        double residualVariance = residualSum / residualDf;
        double f = factorVariance / residualVariance;
        double critical = new FDistribution(factorDf, residualDf).inverseCumulativeProbability(1 - ALPHA);
        return new Analysis(response, means, deviations, factorVariance, residualVariance, f, critical);
    }
}
