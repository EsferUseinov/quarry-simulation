# Quarry Simulation

A discrete-event simulation of an open-pit quarry built on the Petri-object modeling formalism. Six trucks of two capacities (20 t and 50 t) carry ore from three excavators to a single crusher. Each truck is assigned to its own excavator, and trucks queue at the crusher by capacity. Every truck is a Petri-object with a cyclic stochastic Petri net, while the excavators and the crusher are Petri-objects that hold a shared resource place. The simulation loop is a simplified version of the standard algorithm of the PetriObjModelPaint library. The project estimates the mean number of trucks and the utilization of every excavator and the crusher, and runs the experimental study: run length and number of replications, a full factorial experiment and an analysis of variance.

## Requirements

- JDK 25
- Maven 3.9 or newer
- Internet access on the first build, because the petri-math library is downloaded from JitPack

## Build

```
mvn package
```

The build compiles the project, runs the tests and creates `target/quarry-simulation-1.0.0.jar` together with its dependencies in `target/lib`.

## Run

```
java -jar target/quarry-simulation-1.0.0.jar <command> [--option value ...]
```

Without a command a single simulation run is performed and its results are printed.

Main commands:

- `run` performs one simulation run and prints the output characteristics.
- `protocol --horizon 40` prints the event protocol for the first 40 minutes of model time.
- `experiment --out results` runs the whole experimental study and writes the results as text files into the `results` directory.
- `benchmark --out results` compares the speed of the custom simulation loop with the standard library method.

Other commands: `transient`, `replications`, `estimate`, `verify`, `factorial`, `anova-fleet`, `anova-discipline`.

The model configuration can be changed with options, for example:

```
java -jar target/quarry-simulation-1.0.0.jar run --trucks20 0 --trucks50 2 --discipline random --unload-factor 0.95
```

Model options: `--trucks20`, `--trucks50` (trucks of each type per excavator), `--discipline` (`priority` or `random` crusher queue), `--load-factor`, `--travel-factor`, `--unload-factor` (multipliers of the operation times). Run options: `--horizon` (simulated time in minutes), `--warmup` (initial period excluded from statistics), `--seed`. An unknown option prints the list of options allowed for the command.
