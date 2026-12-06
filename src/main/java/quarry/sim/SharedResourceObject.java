package quarry.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import quarry.model.QueueDiscipline;
import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriSim;
import ua.stetsenkoinna.petriobj.StateTime;

public final class SharedResourceObject extends PetriSim {

    private final PetriP free;
    private final QueueDiscipline discipline;
    private final List<CyclicPetriObject> users = new ArrayList<>();
    private final SplittableRandom random;

    public SharedResourceObject(PetriNet net, StateTime timeState, QueueDiscipline discipline, SplittableRandom random) {
        super(net, timeState);
        this.free = net.getListP()[0];
        this.discipline = discipline;
        this.random = random;
    }

    public void addUser(CyclicPetriObject truck) {
        users.add(truck);
    }

    public CyclicPetriObject selectNext() {
        if (free.getMark() == 0) {
            return null;
        }
        CyclicPetriObject best = null;
        int ties = 0;
        for (CyclicPetriObject truck : users) {
            if (!truck.isWaitingFor(free)) {
                continue;
            }
            int order = best == null ? -1 : discipline.compare(truck, best);
            if (order < 0) {
                best = truck;
                ties = 1;
            } else if (order == 0 && random.nextInt(++ties) == 0) {
                best = truck;
            }
        }
        return best;
    }

    public PetriP free() {
        return free;
    }

    public List<CyclicPetriObject> users() {
        return users;
    }

    @Override
    public double getTimeMin() {
        return Double.MAX_VALUE;
    }
}
