package quarry.experiment;

import java.util.function.ToDoubleFunction;

import quarry.sim.QuarryResult;

public enum Response {
    TRUCKS_AT_EXCAVATOR("trucks_at_excavator", 0.05, QuarryResult::meanTrucksAtExcavator),
    TRUCKS_AT_CRUSHER("trucks_at_crusher", 0.05, QuarryResult::trucksAtCrusher),
    EXCAVATOR_UTILIZATION("excavator_utilization", 0.005, QuarryResult::meanExcavatorUtilization),
    CRUSHER_UTILIZATION("crusher_utilization", 0.005, QuarryResult::crusherUtilization),
    THROUGHPUT("throughput_t_per_h", 5.0, QuarryResult::throughputTonsPerHour);

    private final String column;
    private final double accuracy;
    private final ToDoubleFunction<QuarryResult> extractor;

    Response(String column, double accuracy, ToDoubleFunction<QuarryResult> extractor) {
        this.column = column;
        this.accuracy = accuracy;
        this.extractor = extractor;
    }

    public String column() {
        return column;
    }

    public double accuracy() {
        return accuracy;
    }

    public double of(QuarryResult result) {
        return extractor.applyAsDouble(result);
    }
}
