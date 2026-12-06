package quarry.sim;

import java.util.ArrayList;
import java.util.List;

import quarry.model.QuarryNetFactory;
import quarry.model.QuarryNetFactory.TruckNet;

public final class QuarryStatistics {

    private final List<CyclicPetriObject> trucks;
    private final List<TruckNet> truckNets;
    private final List<SharedResourceObject> excavators;
    private final SharedResourceObject crusher;
    private final double warmUp;
    private final double traceInterval;
    private final int size;
    private final double[] current;
    private final double[] integral;
    private final List<QuarryResult.TracePoint> trace = new ArrayList<>();

    private double observedTime;
    private double nextTrace;
    private long unloads20;
    private long unloads50;
    private long tons;
    private double crusherWait20;
    private double crusherWait50;
    private long waits20;
    private long waits50;

    public QuarryStatistics(List<CyclicPetriObject> trucks, List<TruckNet> truckNets, List<SharedResourceObject> excavators, SharedResourceObject crusher,
                            double warmUp, double traceInterval) {
        this.trucks = trucks;
        this.truckNets = truckNets;
        this.excavators = excavators;
        this.crusher = crusher;
        this.warmUp = warmUp;
        this.traceInterval = traceInterval;
        this.size = 2 * excavators.size() + 2;
        this.current = new double[size];
        this.integral = new double[size];
        this.nextTrace = warmUp + traceInterval;
    }

    public void advance(double from, double to) {
        double start = Math.max(from, warmUp);
        if (to <= start) {
            return;
        }
        refreshCurrent();
        while (traceInterval > 0 && nextTrace <= to) {
            accumulate(nextTrace - start);
            start = nextTrace;
            trace.add(new QuarryResult.TracePoint(nextTrace, snapshot(0, List.of())));
            nextTrace += traceInterval;
        }
        accumulate(to - start);
    }

    public void onUnloadStarted(CyclicPetriObject truck, double time) {
        if (time < warmUp) {
            return;
        }
        double wait = time - truck.queueEntryTime();
        if (capacity(truck) >= 50) {
            crusherWait50 += wait;
            waits50++;
        } else {
            crusherWait20 += wait;
            waits20++;
        }
    }

    public void onUnloadFinished(CyclicPetriObject truck, double time) {
        if (time < warmUp) {
            return;
        }
        tons += capacity(truck);
        if (capacity(truck) >= 50) {
            unloads50++;
        } else {
            unloads20++;
        }
    }

    public QuarryResult result(long events) {
        return snapshot(events, List.copyOf(trace));
    }

    private QuarryResult snapshot(long events, List<QuarryResult.TracePoint> points) {
        int e = excavators.size();
        double[] mean = means();
        double[] atExcavator = new double[e];
        double[] excavatorUtilization = new double[e];
        System.arraycopy(mean, 0, atExcavator, 0, e);
        System.arraycopy(mean, e + 1, excavatorUtilization, 0, e);
        double hours = observedTime / 60.0;
        return new QuarryResult(atExcavator, mean[e], excavatorUtilization, mean[2 * e + 1],
                hours > 0 ? tons / hours : 0,
                waits20 > 0 ? crusherWait20 / waits20 : 0,
                waits50 > 0 ? crusherWait50 / waits50 : 0,
                unloads20, unloads50, events, observedTime, points);
    }

    private int capacity(CyclicPetriObject truck) {
        return truckNets.get(truck.index()).spec().capacityTons();
    }

    private void accumulate(double dt) {
        if (dt <= 0) {
            return;
        }
        for (int k = 0; k < size; k++) {
            integral[k] += current[k] * dt;
        }
        observedTime += dt;
    }

    private double[] means() {
        double[] mean = new double[size];
        if (observedTime > 0) {
            for (int k = 0; k < size; k++) {
                mean[k] = integral[k] / observedTime;
            }
        }
        return mean;
    }

    private void refreshCurrent() {
        int e = excavators.size();
        for (int k = 0; k < e; k++) {
            current[k] = 1 - excavators.get(k).free().getMark();
            current[e + 1 + k] = 1 - excavators.get(k).free().getMark();
        }
        double atCrusher = 1 - crusher.free().getMark();
        for (CyclicPetriObject truck : trucks) {
            current[truckNets.get(truck.index()).excavator()] += truck.place(QuarryNetFactory.P_WAIT_LOAD).getMark();
            atCrusher += truck.place(QuarryNetFactory.P_WAIT_UNLOAD).getMark();
        }
        current[e] = atCrusher;
        current[2 * e + 1] = 1 - crusher.free().getMark();
    }
}
