package quarry.sim;

import java.util.List;

public record QuarryResult(double[] trucksAtExcavator, double trucksAtCrusher, double[] excavatorUtilization,
                           double crusherUtilization, double throughputTonsPerHour, double meanCrusherWait20,
                           double meanCrusherWait50, long unloads20, long unloads50, long events,
                           double observedTime, List<TracePoint> trace) {

    public record TracePoint(double time, QuarryResult snapshot) {
    }

    public double meanTrucksAtExcavator() {
        double sum = 0;
        for (double value : trucksAtExcavator) {
            sum += value;
        }
        return sum / trucksAtExcavator.length;
    }

    public double meanExcavatorUtilization() {
        double sum = 0;
        for (double value : excavatorUtilization) {
            sum += value;
        }
        return sum / excavatorUtilization.length;
    }
}
