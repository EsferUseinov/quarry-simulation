package quarry.model;

import java.util.Comparator;

public enum QueueDiscipline {
    PRIORITY_FIFO(Comparator.comparingInt(Queued::priority).reversed()
            .thenComparingDouble(Queued::queueEntryTime)
            .thenComparingInt(Queued::index)),
    FIFO(Comparator.comparingDouble(Queued::queueEntryTime)
            .thenComparing(Comparator.comparingInt(Queued::priority).reversed())
            .thenComparingInt(Queued::index)),
    RANDOM(null);

    private final Comparator<Queued> order;

    QueueDiscipline(Comparator<Queued> order) {
        this.order = order;
    }

    public boolean isRandom() {
        return order == null;
    }

    public boolean precedes(Queued a, Queued b) {
        return order.compare(a, b) < 0;
    }

    public interface Queued {
        int priority();

        double queueEntryTime();

        int index();
    }
}
