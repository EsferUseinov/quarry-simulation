package quarry.sim;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.Consumer;

import quarry.model.QuarryConfig;
import quarry.model.QuarryNetFactory;
import quarry.model.QuarryNetFactory.QuarryNets;
import quarry.model.QuarryNetFactory.TruckNet;
import quarry.model.QueueDiscipline;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.StateTime;

public final class QuarryModel {

    private static final Object LIBRARY_LOCK = new Object();

    private final StateTime timeState = new StateTime();
    private final List<CyclicPetriObject> trucks = new ArrayList<>();
    private final List<SharedResourceObject> excavators = new ArrayList<>();
    private final SharedResourceObject crusher;
    private final Map<PetriP, SharedResourceObject> owners = new IdentityHashMap<>();
    private final RunSettings settings;
    private final QuarryStatistics statistics;
    private final Consumer<String> protocol;

    private double time;
    private long events;

    public QuarryModel(QuarryConfig config, RunSettings settings) {
        this.settings = settings;
        this.protocol = settings.protocol();
        QuarryNets nets;
        SplittableRandom random = new SplittableRandom(settings.seed());
        synchronized (LIBRARY_LOCK) {
            nets = QuarryNetFactory.build(config);
            for (int e = 0; e < config.excavators(); e++) {
                SharedResourceObject excavator = new SharedResourceObject(nets.excavatorNets().get(e), timeState,
                        QueueDiscipline.PRIORITY, random.split());
                excavators.add(excavator);
                owners.put(excavator.free(), excavator);
            }
            crusher = new SharedResourceObject(nets.crusherNet(), timeState, config.crusherDiscipline(),
                    random.split());
            owners.put(crusher.free(), crusher);
            for (TruckNet truckNet : nets.trucks()) {
                CyclicPetriObject truck = new CyclicPetriObject(truckNet.net(), truckNet.index(), timeState,
                        random.split());
                trucks.add(truck);
                excavators.get(truckNet.excavator()).addUser(truck);
                crusher.addUser(truck);
            }
        }
        statistics = new QuarryStatistics(trucks, nets.trucks(), excavators, crusher, settings.warmUp(),
                settings.traceInterval());
    }

    public QuarryResult go() {
        double horizon = settings.horizon();
        timeState.setSimulationTime(horizon);
        timeState.setCurrentTime(0);
        time = 0;
        for (CyclicPetriObject truck : trucks) {
            if (truck.requiredResource() == null) {
                start(truck);
            }
        }
        for (SharedResourceObject excavator : excavators) {
            dispatch(excavator);
        }
        dispatch(crusher);
        while (true) {
            CyclicPetriObject next = null;
            double min = Double.MAX_VALUE;
            for (CyclicPetriObject truck : trucks) {
                if (truck.getTimeMin() < min) {
                    min = truck.getTimeMin();
                    next = truck;
                }
            }
            if (next == null) {
                throw new IllegalStateException("Deadlock at time " + time);
            }
            statistics.advance(time, Math.min(min, horizon));
            if (min > horizon) {
                time = horizon;
                break;
            }
            time = min;
            timeState.setCurrentTime(time);
            complete(next);
        }
        return statistics.result(events);
    }

    public List<CyclicPetriObject> trucks() {
        return trucks;
    }

    public List<SharedResourceObject> excavators() {
        return excavators;
    }

    public SharedResourceObject crusher() {
        return crusher;
    }

    private void complete(CyclicPetriObject truck) {
        int stage = truck.stage();
        String transition = truck.currentTransition().getName();
        truck.finish(time);
        events++;
        if (stage == QuarryNetFactory.T_UNLOAD) {
            statistics.onUnloadFinished(truck, time);
        }
        log("out", truck, transition);
        PetriP required = truck.requiredResource();
        if (required == null) {
            start(truck);
        } else {
            dispatch(owners.get(required));
        }
        PetriP released = truck.releasedResource();
        if (released != null && released != required) {
            dispatch(owners.get(released));
        }
    }

    private void dispatch(SharedResourceObject resource) {
        CyclicPetriObject candidate = resource.selectNext();
        if (candidate != null) {
            start(candidate);
        }
    }

    private void start(CyclicPetriObject truck) {
        if (!truck.tryStart(time)) {
            return;
        }
        if (truck.stage() == QuarryNetFactory.T_UNLOAD) {
            statistics.onUnloadStarted(truck, time);
        }
        log("in", truck, truck.currentTransition().getName());
    }

    private void log(String phase, CyclicPetriObject truck, String transition) {
        if (protocol == null) {
            return;
        }
        StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "t=%10.4f  %-3s %-14s %-8s |",
                time, phase, truck.getName(), transition));
        for (int e = 0; e < excavators.size(); e++) {
            SharedResourceObject excavator = excavators.get(e);
            int waiting = 0;
            for (CyclicPetriObject user : excavator.users()) {
                waiting += user.place(QuarryNetFactory.P_WAIT_LOAD).getMark();
            }
            line.append(String.format(Locale.ROOT, " E%d free=%d wait=%d |", e + 1, excavator.free().getMark(),
                    waiting));
        }
        int waiting = 0;
        for (CyclicPetriObject user : crusher.users()) {
            waiting += user.place(QuarryNetFactory.P_WAIT_UNLOAD).getMark();
        }
        line.append(String.format(Locale.ROOT, " C free=%d wait=%d", crusher.free().getMark(), waiting));
        protocol.accept(line.toString());
    }
}
