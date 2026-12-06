package quarry.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import quarry.model.QueueDiscipline;
import ua.stetsenkoinna.petriobj.ArcIn;
import ua.stetsenkoinna.petriobj.ArcOut;
import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriSim;
import ua.stetsenkoinna.petriobj.PetriT;
import ua.stetsenkoinna.petriobj.StateTime;

public final class CyclicPetriObject extends PetriSim implements QueueDiscipline.Queued {

    private final int index;
    private final SplittableRandom random;
    private final PetriP[] places;
    private final PetriT[] transitions;
    private final PetriP[][] consumed;
    private final PetriP[][] produced;
    private final PetriP[] resource;
    private final int[] successor;

    private int stage;
    private boolean busy;
    private double outTime = Double.MAX_VALUE;
    private double queueEntryTime;
    private PetriP released;

    public CyclicPetriObject(PetriNet net, int index, StateTime timeState, SplittableRandom random) {
        super(net, timeState);
        this.index = index;
        this.random = random;
        this.places = getNet().getListP();
        this.transitions = getNet().getListT();
        requireOrdinaryArcs(net);
        int n = transitions.length;
        consumed = new PetriP[n][];
        produced = new PetriP[n][];
        resource = new PetriP[n];
        successor = new int[n];
        for (int t = 0; t < n; t++) {
            List<Integer> in = transitions[t].getInP();
            List<Integer> out = transitions[t].getOutP();
            consumed[t] = toPlaces(in);
            produced[t] = toPlaces(out);
            for (int p : in) {
                if (out.contains(p)) {
                    resource[t] = places[p];
                }
            }
        }
        for (int t = 0; t < n; t++) {
            successor[t] = findSuccessor(t);
        }
        stage = findInitialStage();
    }

    public boolean tryStart(double time) {
        PetriT transition = transitions[stage];
        if (busy || !transition.condition(places)) {
            return false;
        }
        for (PetriP place : consumed[stage]) {
            place.decreaseMark(1);
        }
        busy = true;
        outTime = time + delay(transition);
        return true;
    }

    public void finish(double time) {
        for (PetriP place : produced[stage]) {
            place.increaseMark(1);
        }
        released = resource[stage];
        busy = false;
        outTime = Double.MAX_VALUE;
        stage = successor[stage];
        queueEntryTime = time;
    }

    @Override
    public double getTimeMin() {
        return outTime;
    }

    public boolean isWaitingFor(PetriP place) {
        return !busy && resource[stage] == place;
    }

    public PetriP requiredResource() {
        return resource[stage];
    }

    public PetriP releasedResource() {
        return released;
    }

    public PetriT currentTransition() {
        return transitions[stage];
    }

    public int stage() {
        return stage;
    }

    public boolean isBusy() {
        return busy;
    }

    public PetriP place(int placeIndex) {
        return places[placeIndex];
    }

    @Override
    public int priority() {
        return transitions[stage].getPriority();
    }

    public double queueEntryTime() {
        return queueEntryTime;
    }

    public int index() {
        return index;
    }

    private double delay(PetriT transition) {
        String distribution = transition.getDistribution();
        if (distribution == null) {
            return transition.getParameter();
        }
        if (distribution.equalsIgnoreCase("exp")) {
            return -transition.getParameter() * Math.log(1.0 - random.nextDouble());
        }
        throw new IllegalStateException("Unsupported distribution: " + distribution);
    }

    private static void requireOrdinaryArcs(PetriNet net) {
        for (ArcIn arc : net.getArcIn()) {
            if (arc.getQuantity() != 1 || arc.getIsInf()) {
                throw new IllegalStateException("Truck net must have only ordinary input arcs of multiplicity 1");
            }
        }
        for (ArcOut arc : net.getArcOut()) {
            if (arc.getQuantity() != 1) {
                throw new IllegalStateException("Truck net must have only output arcs of multiplicity 1");
            }
        }
    }

    private PetriP[] toPlaces(List<Integer> indices) {
        PetriP[] result = new PetriP[indices.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = places[indices.get(i)];
        }
        return result;
    }

    private int findSuccessor(int t) {
        List<Integer> candidates = new ArrayList<>();
        for (PetriP place : produced[t]) {
            if (place == resource[t]) {
                continue;
            }
            for (int u = 0; u < transitions.length; u++) {
                for (PetriP input : consumed[u]) {
                    if (input == place) {
                        candidates.add(u);
                    }
                }
            }
        }
        if (candidates.size() != 1) {
            throw new IllegalStateException("Truck net is not a simple cycle at transition " + t);
        }
        return candidates.getFirst();
    }

    private int findInitialStage() {
        int found = -1;
        for (int t = 0; t < transitions.length; t++) {
            for (PetriP place : consumed[t]) {
                if (place != resource[t] && place.getMark() > 0) {
                    if (found >= 0 || place.getMark() != 1) {
                        throw new IllegalStateException("Truck net must hold exactly one token");
                    }
                    found = t;
                }
            }
        }
        if (found < 0) {
            throw new IllegalStateException("Truck net must hold exactly one token");
        }
        return found;
    }
}
