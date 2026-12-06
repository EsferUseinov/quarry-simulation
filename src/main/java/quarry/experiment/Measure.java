package quarry.experiment;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

import quarry.sim.QuarryResult;

public record Measure(String column, double accuracy, ToDoubleFunction<QuarryResult> extractor) {

    public double of(QuarryResult result) {
        return extractor.applyAsDouble(result);
    }

    public static List<Measure> targets(int excavators) {
        List<Measure> measures = new ArrayList<>();
        for (int e = 0; e < excavators; e++) {
            int index = e;
            measures.add(new Measure("trucks_at_excavator_" + (e + 1), Response.TRUCKS_AT_EXCAVATOR.accuracy(),
                    r -> r.trucksAtExcavator()[index]));
            measures.add(new Measure("excavator_" + (e + 1) + "_utilization", Response.EXCAVATOR_UTILIZATION.accuracy(),
                    r -> r.excavatorUtilization()[index]));
        }
        for (Response response : List.of(Response.TRUCKS_AT_CRUSHER, Response.CRUSHER_UTILIZATION,
                Response.THROUGHPUT)) {
            measures.add(new Measure(response.column(), response.accuracy(), response::of));
        }
        return measures;
    }
}
