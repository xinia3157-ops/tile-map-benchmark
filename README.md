# Loop order in game tile maps (Java)

Code and data for the research paper "Does Loop Order Matter for Game Tile Maps? A Replication of Cache-Locality Effects in Java" (Architecture of Computers, Student Research Challenge 2026/27).

Author: Khadiza Tul Kobra (student ID 77479)

## What this project does

It measures how much slower column-by-column traversal of a Java `int[][]` tile map is than row-by-row traversal. Each tile is incremented once per update. Square maps from 64x64 to 8192x8192 tiles are tested.

## Requirements

- Java 17 or newer (the reported results used Java 21.0.13.0.2)
- The 8192x8192 map needs about 256 MB. If you get an OutOfMemoryError, run with `-Xmx2g`.

## How to run

In IntelliJ IDEA: open the project and run `TileMapBenchmark.main`.

From the command line, in the folder containing `TileMapBenchmark.java`:

```
javac TileMapBenchmark.java
java TileMapBenchmark
```

The run takes a few minutes. Close other programs and plug in the laptop for stable timings. Running the program overwrites `results.csv` and `summary.txt` in the current folder.

## Measurement protocol

- Both loop orders are first run 1,500 times on a 512x512 map as a global warm-up.
- Each timed block repeats the whole-map update until it contains at least 4 million tile updates. The block time is divided by the number of repeats.
- For every size and loop order: 5 warm-up blocks, then 30 measured blocks.
- The procedure is repeated in 3 rounds, and the order that is measured first alternates between rounds.
- The summary reports the median and the interquartile range (Q1-Q3) of the 90 measured blocks per case, and the ratio of column-major to row-major time, pooled and per round.

## Files

- `TileMapBenchmark.java`: the benchmark program.
- `results.csv`: raw timings of the final run (round, size, order, block, ms per update; 1,440 rows).
- `summary.txt`: machine information and the table used in the paper (Table 1).
- `old_runs/`: two preliminary runs made with a simpler timing procedure, which was too noisy for small maps. The raw file of the first preliminary run was overwritten, so only its console table is kept.

## Test machine

Intel Core i5-1334U (10 cores, 12 logical processors), 16 GB DDR4 RAM, Windows 11, Java 21.0.13.0.2, laptop plugged in, other applications closed.

## Notes

Absolute times depend on the hardware, so other machines will give different numbers. Only the overall pattern is expected to carry over.

AI assistance: Claude (Anthropic) helped plan the study and draft the program and paper text. I ran the program, checked the results and sources, and take responsibility for the work.
