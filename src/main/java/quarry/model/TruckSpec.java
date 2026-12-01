package quarry.model;

public record TruckSpec(String name, int capacityTons, int priority, double loadMean, double travelTime,
                        double unloadMean, double returnTime, String loadLaw, String unloadLaw) {

    public static final String EXPONENTIAL = "exp";
    public static final String DETERMINISTIC = "det";

    public static final TruckSpec TRUCK_20 = new TruckSpec("Truck20", 20, 0, 5.0, 2.5, 5.0, 1.5, EXPONENTIAL,
            EXPONENTIAL);
    public static final TruckSpec TRUCK_50 = new TruckSpec("Truck50", 50, 1, 10.0, 3.0, 4.0, 2.0, EXPONENTIAL,
            EXPONENTIAL);

    public TruckSpec {
        if (capacityTons <= 0 || loadMean <= 0 || unloadMean <= 0 || travelTime < 0 || returnTime < 0
                || !isLaw(loadLaw) || !isLaw(unloadLaw)) {
            throw new IllegalArgumentException("Invalid truck specification: " + name);
        }
    }

    private static boolean isLaw(String law) {
        return EXPONENTIAL.equals(law) || DETERMINISTIC.equals(law);
    }

    public TruckSpec scaled(double loadFactor, double travelFactor, double unloadFactor) {
        return new TruckSpec(name, capacityTons, priority, loadMean * loadFactor, travelTime * travelFactor,
                unloadMean * unloadFactor, returnTime * travelFactor, loadLaw, unloadLaw);
    }

    public TruckSpec withLoadMean(double value) {
        return new TruckSpec(name, capacityTons, priority, value, travelTime, unloadMean, returnTime, loadLaw,
                unloadLaw);
    }

    public TruckSpec withTravelTime(double value) {
        return new TruckSpec(name, capacityTons, priority, loadMean, value, unloadMean, returnTime, loadLaw,
                unloadLaw);
    }

    public TruckSpec withUnloadMean(double value) {
        return new TruckSpec(name, capacityTons, priority, loadMean, travelTime, value, returnTime, loadLaw,
                unloadLaw);
    }

    public TruckSpec withReturnTime(double value) {
        return new TruckSpec(name, capacityTons, priority, loadMean, travelTime, unloadMean, value, loadLaw,
                unloadLaw);
    }

    public TruckSpec withLoadLaw(String law) {
        return new TruckSpec(name, capacityTons, priority, loadMean, travelTime, unloadMean, returnTime, law,
                unloadLaw);
    }

    public TruckSpec withUnloadLaw(String law) {
        return new TruckSpec(name, capacityTons, priority, loadMean, travelTime, unloadMean, returnTime, loadLaw,
                law);
    }
}
