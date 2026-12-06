package quarry.model;

public enum QueueDiscipline {
    PRIORITY(true),
    RANDOM(false);

    private final boolean byPriority;

    QueueDiscipline(boolean byPriority) {
        this.byPriority = byPriority;
    }

    public int compare(Queued a, Queued b) {
        return byPriority ? Integer.compare(b.priority(), a.priority()) : 0;
    }

    public interface Queued {
        int priority();
    }
}
