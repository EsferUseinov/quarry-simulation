package quarry.sim;

import java.util.ArrayList;

import quarry.model.QuarryConfig;
import quarry.model.QuarryNetFactory;
import quarry.model.QuarryNetFactory.QuarryNets;
import quarry.model.QuarryNetFactory.TruckNet;
import quarry.model.QueueDiscipline;
import ua.stetsenkoinna.petriobj.PetriObjModel;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriSim;

public final class LibraryModelRunner {

    private LibraryModelRunner() {
    }

    public record LibraryResult(double[] trucksAtExcavator, double trucksAtCrusher, double[] excavatorUtilization,
                                double crusherUtilization) {
    }

    public static LibraryResult run(QuarryConfig config, double horizon) {
        QuarryNets nets = QuarryNetFactory.build(config);
        ArrayList<PetriSim> objects = new ArrayList<>();
        for (TruckNet truck : nets.trucks()) {
            PetriSim object = new PetriSim(truck.net());
            if (config.crusherDiscipline() == QueueDiscipline.PRIORITY) {
                object.setPriority(truck.spec().priority());
            }
            objects.add(object);
        }
        nets.excavatorNets().forEach(net -> objects.add(new PetriSim(net)));
        objects.add(new PetriSim(nets.crusherNet()));
        PetriObjModel model = new PetriObjModel(objects);
        model.setIsProtokol(false);
        model.go(horizon);

        int e = config.excavators();
        double[] atExcavator = new double[e];
        double[] excavatorUtilization = new double[e];
        for (int k = 0; k < e; k++) {
            excavatorUtilization[k] = 1 - nets.excavatorFree(k).getMean();
            atExcavator[k] = excavatorUtilization[k];
        }
        double crusherUtilization = 1 - nets.crusherFree().getMean();
        double atCrusher = crusherUtilization;
        for (TruckNet truck : nets.trucks()) {
            PetriP[] places = truck.net().getListP();
            atExcavator[truck.excavator()] += places[QuarryNetFactory.P_WAIT_LOAD].getMean();
            atCrusher += places[QuarryNetFactory.P_WAIT_UNLOAD].getMean();
        }
        return new LibraryResult(atExcavator, atCrusher, excavatorUtilization, crusherUtilization);
    }
}
