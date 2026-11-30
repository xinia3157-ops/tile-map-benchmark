import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Compares row-by-row vs column-by-column traversal of a 2D game tile map (version 3).
 *
 * Changes compared with the first version, to reduce timing noise:
 *  - a global warm-up of both loops before anything is measured
 *  - small maps are updated several times inside one timed block (so every timed block lasts
 *    long enough for the timer to be accurate); the block time is divided by the repeats
 *  - 30 measured blocks per case (instead of 10), repeated in 3 rounds, alternating which loop order goes first
 *  - reports median and interquartile range (Q1-Q3), plus the ratio of each round separately
 *
 * Output: results.csv (every raw timing) and summary.txt (the tables for the paper).
 */
public class TileMapBenchmark {

    static final int ROUNDS = 3;
    static final int WARMUP_BLOCKS = 5;      // timed blocks thrown away for every case
    static final int MEASURED_BLOCKS = 30;   // timed blocks kept for every case and round
    static final long TARGET_TILE_UPDATES = 4_000_000L; // minimum work inside one timed block
    static final int[] SIZES = {64, 128, 256, 512, 1024, 2048, 4096, 8192};

    // Row by row: the outer loop picks the row, the inner loop walks along it.
    static void updateRowMajor(int[][] map) {
        int n = map.length;
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                map[r][c] += 1;
            }
        }
    }

    // Column by column: same work, but loops swapped, so we jump between rows.
    static void updateColumnMajor(int[][] map) {
        int n = map.length;
        for (int c = 0; c < n; c++) {
            for (int r = 0; r < n; r++) {
                map[r][c] += 1;
            }
        }
    }

    interface Update { void run(int[][] map); }

    static int repeats(int n) {
        return (int) Math.max(1, TARGET_TILE_UPDATES / ((long) n * n));
    }

    // Times one block: `reps` full-map updates; returns milliseconds per single full-map update.
    static double timeBlock(Update u, int[][] map, int reps) {
        long t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) u.run(map);
        return (System.nanoTime() - t0) / 1e6 / reps;
    }

    static double percentile(List<Double> values, double p) {
        List<Double> s = new ArrayList<>(values);
        Collections.sort(s);
        double pos = p * (s.size() - 1);
        int lo = (int) Math.floor(pos), hi = (int) Math.ceil(pos);
        return s.get(lo) + (s.get(hi) - s.get(lo)) * (pos - lo);
    }

    static double median(List<Double> v) { return percentile(v, 0.5); }

    static long checksum(int[][] map) {   // using the result stops Java from skipping the work
        long sum = 0;
        for (int[] row : map) sum += row[0] + row[row.length - 1];
        return sum;
    }

    public static void main(String[] args) throws Exception {
        StringBuilder out = new StringBuilder();
        out.append("Java version: ").append(System.getProperty("java.version")).append('\n');
        out.append("OS: ").append(System.getProperty("os.name")).append(' ')
                .append(System.getProperty("os.version")).append('\n');
        out.append("Logical processors: ").append(Runtime.getRuntime().availableProcessors()).append('\n');
        out.append("Max heap (MB): ").append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append('\n');
        out.append("Protocol: ").append(ROUNDS).append(" rounds x ").append(MEASURED_BLOCKS)
                .append(" measured blocks per case, ").append(WARMUP_BLOCKS)
                .append(" warm-up blocks, each block >= ").append(TARGET_TILE_UPDATES).append(" tile updates\n\n");
        System.out.print(out);

        // Global warm-up so the Java compiler has optimised both loops before any measurement.
        System.out.println("Warm-up ...");
        int[][] w = new int[512][512];
        long guard = 0;
        for (int i = 0; i < 1500; i++) {
            updateRowMajor(w);
            updateColumnMajor(w);
        }
        guard += checksum(w);

        int S = SIZES.length;
        // samples[size][order][round] -> list of ms values. order 0 = row-major, 1 = column-major
        List<List<List<List<Double>>>> samples = new ArrayList<>();
        for (int s = 0; s < S; s++) {
            List<List<List<Double>>> perOrder = new ArrayList<>();
            for (int o = 0; o < 2; o++) {
                List<List<Double>> perRound = new ArrayList<>();
                for (int r = 0; r < ROUNDS; r++) perRound.add(new ArrayList<>());
                perOrder.add(perRound);
            }
            samples.add(perOrder);
        }
        boolean[] ran = new boolean[S];

        try (PrintWriter csv = new PrintWriter("results.csv")) {
            csv.println("round,size,order,block,ms_per_update");
            for (int round = 0; round < ROUNDS; round++) {
                System.out.println("Round " + (round + 1) + " of " + ROUNDS + " ...");
                for (int s = 0; s < S; s++) {
                    int n = SIZES[s];
                    int[][] map;
                    try {
                        map = new int[n][n];
                    } catch (OutOfMemoryError e) {
                        continue;   // reported as "not run" below
                    }
                    ran[s] = true;
                    int reps = repeats(n);
                    // Alternate which order goes first, so drift (heat, background tasks) hits both equally.
                    int[] orders = (round % 2 == 0) ? new int[]{0, 1} : new int[]{1, 0};
                    for (int o : orders) {
                        Update u = (o == 0) ? TileMapBenchmark::updateRowMajor : TileMapBenchmark::updateColumnMajor;
                        for (int i = 0; i < WARMUP_BLOCKS; i++) timeBlock(u, map, reps);
                        for (int i = 0; i < MEASURED_BLOCKS; i++) {
                            double ms = timeBlock(u, map, reps);
                            samples.get(s).get(o).get(round).add(ms);
                            csv.println((round + 1) + "," + n + "," + (o == 0 ? "row" : "col") + "," + i + "," + ms);
                        }
                    }
                    guard += checksum(map);
                }
            }
        }

        StringBuilder t = new StringBuilder();
        t.append("TABLE: all rounds pooled (").append(ROUNDS * MEASURED_BLOCKS).append(" blocks per case). ms = milliseconds per full-map update.\n");
        t.append("size | tiles | row median ms | row Q1-Q3 ms | col median ms | col Q1-Q3 ms | ratio col/row | ratio per round\n");
        for (int s = 0; s < S; s++) {
            int n = SIZES[s];
            if (!ran[s]) {
                t.append(n).append(" x ").append(n).append(" | not run: out of memory (add -Xmx2g in VM options, or drop this size)\n");
                continue;
            }
            List<Double> rowAll = new ArrayList<>(), colAll = new ArrayList<>();
            StringBuilder perRound = new StringBuilder();
            for (int r = 0; r < ROUNDS; r++) {
                rowAll.addAll(samples.get(s).get(0).get(r));
                colAll.addAll(samples.get(s).get(1).get(r));
                double rr = median(samples.get(s).get(1).get(r)) / median(samples.get(s).get(0).get(r));
                perRound.append(String.format("%.2f", rr)).append(r < ROUNDS - 1 ? " / " : "");
            }
            double mr = median(rowAll), mc = median(colAll);
            t.append(String.format("%d x %d | %,d | %.4f | %.4f-%.4f | %.4f | %.4f-%.4f | %.2f | %s%n",
                    n, n, (long) n * n, mr, percentile(rowAll, 0.25), percentile(rowAll, 0.75),
                    mc, percentile(colAll, 0.25), percentile(colAll, 0.75), mc / mr, perRound));
        }
        System.out.println();
        System.out.print(t);
        out.append(t);
        try (PrintWriter txt = new PrintWriter("summary.txt")) {
            txt.print(out);
        }
        System.out.println("\nDone. Files created: results.csv and summary.txt (checksum " + guard + ")");
    }
}