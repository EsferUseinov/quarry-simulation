package quarry.experiment;

public final class Stats {

    private Stats() {
    }

    public static double mean(double[] values) {
        double sum = 0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    public static double sampleVariance(double[] values) {
        if (values.length < 2) {
            return 0;
        }
        double mean = mean(values);
        double sum = 0;
        for (double value : values) {
            sum += (value - mean) * (value - mean);
        }
        return sum / (values.length - 1);
    }

    public static double sampleDeviation(double[] values) {
        return Math.sqrt(sampleVariance(values));
    }

    public static int chebyshevReplications(double deviation, double epsilon, double confidence) {
        return (int) Math.ceil(deviation * deviation / (epsilon * epsilon * (1 - confidence)));
    }
}
