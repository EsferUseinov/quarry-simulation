package quarry.model;

public record QuarryConfig(int excavators, int trucks20PerExcavator, int trucks50PerExcavator, double loadFactor,
                           double travelFactor, double unloadFactor, QueueDiscipline crusherDiscipline,
                           TruckSpec base20, TruckSpec base50) {

    public static final QuarryConfig BASE = new QuarryConfig(3, 1, 1, 1.0, 1.0, 1.0, QueueDiscipline.PRIORITY_FIFO,
            TruckSpec.TRUCK_20, TruckSpec.TRUCK_50);

    public QuarryConfig {
        if (excavators <= 0 || trucks20PerExcavator < 0 || trucks50PerExcavator < 0
                || trucks20PerExcavator + trucks50PerExcavator == 0
                || loadFactor <= 0 || travelFactor < 0 || unloadFactor <= 0
                || base20 == null || base50 == null) {
            throw new IllegalArgumentException("Invalid quarry configuration");
        }
    }

    public TruckSpec truck20() {
        return base20.scaled(loadFactor, travelFactor, unloadFactor);
    }

    public TruckSpec truck50() {
        return base50.scaled(loadFactor, travelFactor, unloadFactor);
    }

    public QuarryConfig withExcavators(int count) {
        return new QuarryConfig(count, trucks20PerExcavator, trucks50PerExcavator, loadFactor, travelFactor,
                unloadFactor, crusherDiscipline, base20, base50);
    }

    public QuarryConfig withFleet(int trucks20, int trucks50) {
        return new QuarryConfig(excavators, trucks20, trucks50, loadFactor, travelFactor, unloadFactor,
                crusherDiscipline, base20, base50);
    }

    public QuarryConfig withDiscipline(QueueDiscipline discipline) {
        return new QuarryConfig(excavators, trucks20PerExcavator, trucks50PerExcavator, loadFactor, travelFactor,
                unloadFactor, discipline, base20, base50);
    }

    public QuarryConfig withLoadFactor(double factor) {
        return new QuarryConfig(excavators, trucks20PerExcavator, trucks50PerExcavator, factor, travelFactor,
                unloadFactor, crusherDiscipline, base20, base50);
    }

    public QuarryConfig withTravelFactor(double factor) {
        return new QuarryConfig(excavators, trucks20PerExcavator, trucks50PerExcavator, loadFactor, factor,
                unloadFactor, crusherDiscipline, base20, base50);
    }

    public QuarryConfig withUnloadFactor(double factor) {
        return new QuarryConfig(excavators, trucks20PerExcavator, trucks50PerExcavator, loadFactor, travelFactor,
                factor, crusherDiscipline, base20, base50);
    }

    public QuarryConfig withTrucks(TruckSpec truck20, TruckSpec truck50) {
        return new QuarryConfig(excavators, trucks20PerExcavator, trucks50PerExcavator, loadFactor, travelFactor,
                unloadFactor, crusherDiscipline, truck20, truck50);
    }

    public String describe() {
        return String.format(java.util.Locale.ROOT,
                "%d excavators, %d * 20 t + %d * 50 t per excavator, load * %.2f, travel * %.2f, unload * %.2f, crusher queue %s",
                excavators, trucks20PerExcavator, trucks50PerExcavator, loadFactor, travelFactor, unloadFactor,
                crusherDiscipline);
    }
}
