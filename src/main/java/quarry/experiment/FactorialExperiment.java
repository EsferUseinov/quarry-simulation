package quarry.experiment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

import org.apache.commons.math3.distribution.FDistribution;
import org.apache.commons.math3.distribution.TDistribution;

import quarry.model.QuarryConfig;

public final class FactorialExperiment {

    public static final double ALPHA = 0.05;

    public record Factor(String name, double low, double high, BiFunction<QuarryConfig, Double, QuarryConfig> apply) {
    }

    public record Term(String name, double coefficient, double t, boolean significant) {
    }

    public record Analysis(Response response, double[] cellMeans, double[] cellVariances, double cochranG,
                           double cochranCritical, double reproducibilityVariance, double studentCritical,
                           List<Term> terms, double adequacyF, double adequacyCritical, int adequacyDf) {

        public boolean reproducible() {
            return cochranG < cochranCritical;
        }

        public boolean adequate() {
            return adequacyDf == 0 || adequacyF < adequacyCritical;
        }
    }

    public record Result(QuarryConfig base, List<Factor> factors, int replications, double[][] plan, List<Replications> cells,
                         List<Analysis> analyses) {

        public List<String> report() {
            List<String> lines = new ArrayList<>();
            int n = plan.length;
            lines.add(String.format(Locale.ROOT, "Full factorial design 2^%d, %d runs per point, alpha = %.2f",
                    factors.size(), replications, ALPHA));
            lines.add("Base configuration: " + base.describe());
            for (int i = 0; i < factors.size(); i++) {
                Factor f = factors.get(i);
                lines.add(String.format(Locale.ROOT, "x%d = %s: low %.3f (-1), high %.3f (+1)", i + 1, f.name(),
                        f.low(), f.high()));
            }
            for (Analysis a : analyses) {
                lines.add("");
                lines.add("Response: " + a.response().column());
                StringBuilder header = new StringBuilder("point");
                for (int i = 0; i < factors.size(); i++) {
                    header.append(String.format(Locale.ROOT, "%5s", "x" + (i + 1)));
                }
                header.append(String.format(Locale.ROOT, "%14s%14s", "mean", "variance"));
                lines.add(header.toString());
                for (int r = 0; r < n; r++) {
                    StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "%5d", r + 1));
                    for (int i = 0; i < factors.size(); i++) {
                        row.append(String.format(Locale.ROOT, "%5s", plan[r][i] > 0 ? "+1" : "-1"));
                    }
                    row.append(String.format(Locale.ROOT, "%14.5f%14.7f", a.cellMeans()[r], a.cellVariances()[r]));
                    lines.add(row.toString());
                }
                lines.add(String.format(Locale.ROOT, "Cochran: G = %.4f, G_crit = %.4f, %s", a.cochranG(),
                        a.cochranCritical(), a.reproducible() ? "experiment is reproducible" : "experiment is not reproducible"));
                lines.add(String.format(Locale.ROOT, "Reproducibility variance s2 = %.7f, t_crit = %.4f",
                        a.reproducibilityVariance(), a.studentCritical()));
                StringBuilder equation = new StringBuilder("y =");
                for (Term term : a.terms()) {
                    lines.add(String.format(Locale.ROOT, "  b_%-8s = %12.6f   t = %10.3f   %s", term.name(),
                            term.coefficient(), term.t(), term.significant() ? "significant" : "not significant"));
                    if (term.significant()) {
                        equation.append(String.format(Locale.ROOT, " %+.5f", term.coefficient()));
                        if (!term.name().equals("0")) {
                            for (char index : term.name().toCharArray()) {
                                equation.append("*x").append(index);
                            }
                        }
                    }
                }
                lines.add("Regression (significant terms): " + equation);
                if (a.adequacyDf() > 0) {
                    lines.add(String.format(Locale.ROOT, "Fisher: F = %.4f, F_crit = %.4f, %s", a.adequacyF(),
                            a.adequacyCritical(), a.adequate() ? "regression is adequate" : "regression is not adequate"));
                } else {
                    lines.add("Fisher: all terms significant, model is saturated");
                }
            }
            return lines;
        }
    }

    private FactorialExperiment() {
    }

    public static Result run(QuarryConfig base, List<Factor> factors, int replications, double horizon,
                             double warmUp, long seedBase) {
        int k = factors.size();
        int n = 1 << k;
        double[][] plan = new double[n][k];
        List<Replications> cells = new ArrayList<>();
        for (int r = 0; r < n; r++) {
            QuarryConfig config = base;
            for (int i = 0; i < k; i++) {
                plan[r][i] = ((r >> i) & 1) == 1 ? 1 : -1;
                Factor f = factors.get(i);
                config = f.apply().apply(config, plan[r][i] > 0 ? f.high() : f.low());
            }
            cells.add(Replications.run(config, horizon, warmUp, replications, seedBase + r * Replications.SEED_STRIDE));
        }
        List<Analysis> analyses = new ArrayList<>();
        for (Response response : Response.values()) {
            analyses.add(analyze(response, plan, cells, replications));
        }
        return new Result(base, factors, replications, plan, cells, analyses);
    }

    private static Analysis analyze(Response response, double[][] plan, List<Replications> cells, int m) {
        int n = plan.length;
        int k = plan[0].length;
        double[] means = new double[n];
        double[] variances = new double[n];
        double sumVariance = 0;
        double maxVariance = 0;
        for (int r = 0; r < n; r++) {
            double[] values = cells.get(r).values(response);
            means[r] = Stats.mean(values);
            variances[r] = Stats.sampleVariance(values);
            sumVariance += variances[r];
            maxVariance = Math.max(maxVariance, variances[r]);
        }
        int f = m - 1;
        double fValue = new FDistribution(f, (double) (n - 1) * f).inverseCumulativeProbability(1 - ALPHA / n);
        double cochranCritical = fValue / (fValue + n - 1);
        double cochranG = sumVariance > 0 ? maxVariance / sumVariance : 0;
        double reproducibility = sumVariance / n;
        int errorDf = n * (m - 1);
        double studentCritical = new TDistribution(errorDf).inverseCumulativeProbability(1 - ALPHA / 2);
        double coefficientDeviation = Math.sqrt(reproducibility / (n * m));

        List<Term> terms = new ArrayList<>();
        double[] predicted = new double[n];
        int significantCount = 0;
        for (int mask = 0; mask < n; mask++) {
            double b = 0;
            for (int r = 0; r < n; r++) {
                b += sign(plan[r], mask) * means[r];
            }
            b /= n;
            double t = coefficientDeviation > 0 ? Math.abs(b) / coefficientDeviation : Double.POSITIVE_INFINITY;
            boolean significant = t > studentCritical;
            terms.add(new Term(termName(mask, k), b, t, significant));
            if (significant) {
                significantCount++;
                for (int r = 0; r < n; r++) {
                    predicted[r] += b * sign(plan[r], mask);
                }
            }
        }
        int adequacyDf = n - significantCount;
        double adequacyF = 0;
        double adequacyCritical = 0;
        if (adequacyDf > 0) {
            double residual = 0;
            for (int r = 0; r < n; r++) {
                residual += (predicted[r] - means[r]) * (predicted[r] - means[r]);
            }
            double adequacyVariance = m * residual / adequacyDf;
            adequacyF = adequacyVariance / reproducibility;
            adequacyCritical = new FDistribution(adequacyDf, errorDf).inverseCumulativeProbability(1 - ALPHA);
        }
        return new Analysis(response, means, variances, cochranG, cochranCritical, reproducibility, studentCritical,
                terms, adequacyF, adequacyCritical, adequacyDf);
    }

    private static double sign(double[] row, int mask) {
        double s = 1;
        for (int i = 0; i < row.length; i++) {
            if (((mask >> i) & 1) == 1) {
                s *= row[i];
            }
        }
        return s;
    }

    private static String termName(int mask, int k) {
        if (mask == 0) {
            return "0";
        }
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < k; i++) {
            if (((mask >> i) & 1) == 1) {
                name.append(i + 1);
            }
        }
        return name.toString();
    }
}
