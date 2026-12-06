package quarry.model;

import java.util.ArrayList;
import java.util.List;

import ua.stetsenkoinna.petriobj.ArcIn;
import ua.stetsenkoinna.petriobj.ArcOut;
import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriT;

public final class QuarryNetFactory {

    public static final int P_WAIT_LOAD = 0;
    public static final int P_EXCAVATOR_FREE = 1;
    public static final int P_LOADED = 2;
    public static final int P_WAIT_UNLOAD = 3;
    public static final int P_CRUSHER_FREE = 4;
    public static final int P_UNLOADED = 5;

    public static final int T_LOAD = 0;
    public static final int T_TRAVEL = 1;
    public static final int T_UNLOAD = 2;
    public static final int T_RETURN = 3;

    private QuarryNetFactory() {
    }

    public record TruckNet(int index, int excavator, TruckSpec spec, PetriNet net) {
    }

    public record QuarryNets(List<PetriNet> excavatorNets, PetriNet crusherNet, List<TruckNet> trucks) {

        public PetriP excavatorFree(int excavator) {
            return excavatorNets.get(excavator).getListP()[0];
        }

        public PetriP crusherFree() {
            return crusherNet.getListP()[0];
        }
    }

    public static QuarryNets build(QuarryConfig config) {
        List<PetriNet> excavatorNets = new ArrayList<>();
        for (int e = 0; e < config.excavators(); e++) {
            excavatorNets.add(resourceNet("Excavator" + (e + 1), "ExcavatorFree"));
        }
        PetriNet crusherNet = resourceNet("Crusher", "CrusherFree");
        PetriP crusherFree = crusherNet.getListP()[0];

        List<TruckNet> trucks = new ArrayList<>();
        for (int e = 0; e < config.excavators(); e++) {
            PetriP excavatorFree = excavatorNets.get(e).getListP()[0];
            for (int k = 0; k < config.trucks50PerExcavator(); k++) {
                trucks.add(truckNet(trucks.size(), e, config.truck50(), excavatorFree, crusherFree));
            }
            for (int k = 0; k < config.trucks20PerExcavator(); k++) {
                trucks.add(truckNet(trucks.size(), e, config.truck20(), excavatorFree, crusherFree));
            }
        }
        return new QuarryNets(excavatorNets, crusherNet, trucks);
    }

    private static PetriNet resourceNet(String netName, String placeName) {
        return new PetriNet(netName, new PetriP[]{new PetriP(placeName, 1)}, new PetriT[0], new ArcIn[0],
                new ArcOut[0]);
    }

    private static TruckNet truckNet(int index, int excavator, TruckSpec spec, PetriP excavatorFree,
                                     PetriP crusherFree) {
        PetriP[] places = new PetriP[6];
        places[P_WAIT_LOAD] = new PetriP("WaitLoad", 1);
        places[P_EXCAVATOR_FREE] = excavatorFree;
        places[P_LOADED] = new PetriP("Loaded", 0);
        places[P_WAIT_UNLOAD] = new PetriP("WaitUnload", 0);
        places[P_CRUSHER_FREE] = crusherFree;
        places[P_UNLOADED] = new PetriP("Unloaded", 0);

        PetriT[] transitions = new PetriT[4];
        transitions[T_LOAD] = timed("Load", spec.loadMean(), distribution(spec.loadLaw()), spec.priority());
        transitions[T_TRAVEL] = timed("Travel", spec.travelTime(), null, 0);
        transitions[T_UNLOAD] = timed("Unload", spec.unloadMean(), distribution(spec.unloadLaw()), spec.priority());
        transitions[T_RETURN] = timed("Return", spec.returnTime(), null, 0);
        for (int t = 0; t < transitions.length; t++) {
            transitions[t].setNumber(t);
        }

        ArcIn[] in = {
                new ArcIn(P_WAIT_LOAD, T_LOAD, 1),
                new ArcIn(P_EXCAVATOR_FREE, T_LOAD, 1),
                new ArcIn(P_LOADED, T_TRAVEL, 1),
                new ArcIn(P_WAIT_UNLOAD, T_UNLOAD, 1),
                new ArcIn(P_CRUSHER_FREE, T_UNLOAD, 1),
                new ArcIn(P_UNLOADED, T_RETURN, 1)
        };
        ArcOut[] out = {
                new ArcOut(T_LOAD, P_LOADED, 1),
                new ArcOut(T_LOAD, P_EXCAVATOR_FREE, 1),
                new ArcOut(T_TRAVEL, P_WAIT_UNLOAD, 1),
                new ArcOut(T_UNLOAD, P_UNLOADED, 1),
                new ArcOut(T_UNLOAD, P_CRUSHER_FREE, 1),
                new ArcOut(T_RETURN, P_WAIT_LOAD, 1)
        };
        String name = spec.name() + "_E" + (excavator + 1) + "_" + (index + 1);
        return new TruckNet(index, excavator, spec, new PetriNet(name, places, transitions, in, out));
    }

    private static String distribution(String law) {
        return TruckSpec.EXPONENTIAL.equals(law) ? "exp" : null;
    }

    private static PetriT timed(String name, double delay, String distribution, int priority) {
        PetriT transition = new PetriT(name, delay, priority);
        transition.setDistribution(distribution, delay);
        return transition;
    }
}
