package quarry.sim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import quarry.model.QuarryConfig;
import quarry.model.QuarryNetFactory;
import quarry.model.QueueDiscipline;
import quarry.model.TruckSpec;
import ua.stetsenkoinna.petriobj.ArcIn;
import ua.stetsenkoinna.petriobj.ArcOut;
import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriT;
import ua.stetsenkoinna.petriobj.StateTime;

class QuarryModelTest {

    private static final double HORIZON = 200_000;
    private static final double WARM_UP = 1_000;

    @Test
    void tokenInvariantsHoldAfterEveryEvent() {
        for (long seed = 1; seed <= 20; seed++) {
            List<String> violations = new ArrayList<>();
            QuarryModel[] holder = new QuarryModel[1];
            RunSettings settings = RunSettings.of(500, 0, seed).withProtocol(line -> {
                String problem = checkInvariants(holder[0]);
                if (problem != null) {
                    violations.add(problem + " after " + line);
                }
            });
            holder[0] = new QuarryModel(QuarryConfig.BASE, settings);
            holder[0].go();
            assertTrue(violations.isEmpty(), () -> violations.getFirst());
        }
    }

    @Test
    void heavierTruckLoadsFirstAtTimeZero() {
        List<String> lines = new ArrayList<>();
        new QuarryModel(QuarryConfig.BASE, RunSettings.of(1, 0, 7).withProtocol(lines::add)).go();
        long loadStarts = lines.stream().filter(l -> l.contains(" in ") && l.contains("Load")).count();
        assertEquals(3, loadStarts);
        assertTrue(lines.stream().filter(l -> l.contains(" in ") && l.contains("Load"))
                .allMatch(l -> l.contains("Truck50")));
    }

    @Test
    void sameSeedGivesSameResult() {
        QuarryResult a = new QuarryModel(QuarryConfig.BASE, RunSettings.of(20_000, 500, 42)).go();
        QuarryResult b = new QuarryModel(QuarryConfig.BASE, RunSettings.of(20_000, 500, 42)).go();
        assertArrayEquals(a.trucksAtExcavator(), b.trucksAtExcavator());
        assertEquals(a.trucksAtCrusher(), b.trucksAtCrusher());
        assertEquals(a.events(), b.events());
    }

    @Test
    void crusherUtilizationEqualsArrivalRateTimesServiceTime() {
        QuarryResult r = run(QuarryConfig.BASE, 3);
        double busyTime = r.unloads20() * TruckSpec.TRUCK_20.unloadMean() + r.unloads50() * TruckSpec.TRUCK_50.unloadMean();
        assertEquals(busyTime / r.observedTime(), r.crusherUtilization(), 0.01);
    }

    @Test
    void excavatorUtilizationEqualsArrivalRateTimesServiceTime() {
        QuarryResult r = run(QuarryConfig.BASE, 4);
        double busyTime = r.unloads20() * TruckSpec.TRUCK_20.loadMean() + r.unloads50() * TruckSpec.TRUCK_50.loadMean();
        assertEquals(busyTime / (3 * r.observedTime()), r.meanExcavatorUtilization(), 0.01);
    }

    @Test
    void littleLawHoldsAtCrusher() {
        QuarryResult r = run(QuarryConfig.BASE, 5);
        double lambda20 = r.unloads20() / r.observedTime();
        double lambda50 = r.unloads50() / r.observedTime();
        double expected = lambda20 * (r.meanCrusherWait20() + TruckSpec.TRUCK_20.unloadMean())
                + lambda50 * (r.meanCrusherWait50() + TruckSpec.TRUCK_50.unloadMean());
        assertEquals(expected, r.trucksAtCrusher(), 0.03 * expected);
    }

    @Test
    void trucksAreConservedOnAverage() {
        QuarryResult r = run(QuarryConfig.BASE, 6);
        double travelling = 0;
        double cycles20 = r.unloads20() / r.observedTime();
        double cycles50 = r.unloads50() / r.observedTime();
        travelling += cycles20 * (TruckSpec.TRUCK_20.travelTime() + TruckSpec.TRUCK_20.returnTime());
        travelling += cycles50 * (TruckSpec.TRUCK_50.travelTime() + TruckSpec.TRUCK_50.returnTime());
        double total = 3 * r.meanTrucksAtExcavator() + r.trucksAtCrusher() + travelling;
        assertEquals(6.0, total, 0.05);
    }

    @Test
    void priorityShortensWaitOfHeavyTrucks() {
        QuarryResult priority = run(QuarryConfig.BASE, 8);
        QuarryResult random = run(QuarryConfig.BASE.withDiscipline(QueueDiscipline.RANDOM), 8);
        assertTrue(priority.meanCrusherWait50() < priority.meanCrusherWait20());
        assertTrue(priority.meanCrusherWait50() < random.meanCrusherWait50());
        assertEquals(random.meanCrusherWait20(), random.meanCrusherWait50(), 0.1 * random.meanCrusherWait20());
    }

    @Test
    void fasterUnloadingIncreasesThroughput() {
        QuarryResult base = run(QuarryConfig.BASE, 9);
        QuarryResult faster = run(QuarryConfig.BASE.withUnloadFactor(0.8), 9);
        assertTrue(faster.throughputTonsPerHour() > base.throughputTonsPerHour());
        assertTrue(faster.trucksAtCrusher() < base.trucksAtCrusher());
        assertTrue(faster.meanExcavatorUtilization() > base.meanExcavatorUtilization());
    }

    @Test
    void agreesWithLibraryAlgorithm() {
        QuarryConfig config = QuarryConfig.BASE;
        int runs = 10;
        double own = 0;
        double library = 0;
        double ownQueue = 0;
        double libraryQueue = 0;
        for (int i = 0; i < runs; i++) {
            QuarryResult r = new QuarryModel(config, RunSettings.of(HORIZON, 0, 1000 + i)).go();
            LibraryModelRunner.LibraryResult l = LibraryModelRunner.run(config, HORIZON);
            own += r.crusherUtilization();
            library += l.crusherUtilization();
            ownQueue += r.trucksAtCrusher();
            libraryQueue += l.trucksAtCrusher();
        }
        assertEquals(library / runs, own / runs, 0.005);
        assertEquals(libraryQueue / runs, ownQueue / runs, 0.05);
    }

    @Test
    void rejectsArcsWithMultiplicityAboveOne() {
        PetriP[] places = {new PetriP("A", 1), new PetriP("B", 0)};
        PetriT[] transitions = {new PetriT("T0", 1.0, 0), new PetriT("T1", 1.0, 0)};
        for (int t = 0; t < transitions.length; t++) {
            transitions[t].setNumber(t);
        }
        PetriNet net = new PetriNet("Invalid", places, transitions,
                new ArcIn[]{new ArcIn(0, 0, 2), new ArcIn(1, 1, 1)},
                new ArcOut[]{new ArcOut(0, 1, 1), new ArcOut(1, 0, 1)});
        assertThrows(IllegalStateException.class,
                () -> new CyclicPetriObject(net, 0, new StateTime(), new SplittableRandom(1)));
    }

    private static QuarryResult run(QuarryConfig config, long seed) {
        return new QuarryModel(config, RunSettings.of(HORIZON, WARM_UP, seed)).go();
    }

    private static String checkInvariants(QuarryModel model) {
        for (CyclicPetriObject truck : model.trucks()) {
            int tokens = truck.isBusy() ? 1 : 0;
            for (int p : new int[]{QuarryNetFactory.P_WAIT_LOAD, QuarryNetFactory.P_LOADED,
                    QuarryNetFactory.P_WAIT_UNLOAD, QuarryNetFactory.P_UNLOADED}) {
                tokens += truck.place(p).getMark();
            }
            if (tokens != 1) {
                return "Truck " + truck.getName() + " holds " + tokens + " tokens";
            }
        }
        for (SharedResourceObject resource : resources(model)) {
            PetriP free = resource.free();
            long using = resource.users().stream()
                    .filter(t -> t.isBusy() && t.currentTransition().getInP().size() == 2
                            && t.requiredResource() == free)
                    .count();
            if (free.getMark() + using != 1) {
                return "Resource " + resource.getName() + " has free=" + free.getMark() + " and users=" + using;
            }
        }
        return null;
    }

    private static List<SharedResourceObject> resources(QuarryModel model) {
        List<SharedResourceObject> resources = new ArrayList<>(model.excavators());
        resources.add(model.crusher());
        return resources;
    }
}
