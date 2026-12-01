package test.bench;

import asg.Main;
import com.sun.management.ThreadMXBean;
import test.ownedmetadata.OM;
import test.ownedmetadata.OMGraph;
import test.ownedmetadata.OMLeaf;
import test.ownedmetadata.OMNodeGraphs;
import test.stmt.TSNodeGraphs;

import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Measures graph operations and warm generator invocations. Run after testClasses:
 * <pre>java -Xms1g -Xmx1g -XX:+UseParallelGC -XX:ActiveProcessorCount=6 -cp build/classes/java/test
 * test.bench.ArtifactPipelineBench ast pipeline 2500 24</pre>
 * For schema generation, use the test runtime classpath and arguments
 * {@code schema input.parseq output-directory rounds}.
 * The metadata workload uses tracked lists, a map with node keys and values, and an untracked alias.
 * The size is the number of blocks for ast or leaves for metadata. Compare separate JVM runs.
 */
public final class ArtifactPipelineBench {
    private static volatile Object sink;

    public static void main(String[] args) {
        if (args.length != 4) {
            throw new IllegalArgumentException("Expected ast|metadata operation size rounds, or schema input output rounds");
        }
        String shape = args[0];
        int rounds = Integer.parseInt(args[3]);
        if (rounds < 1) throw new IllegalArgumentException("Rounds must be positive");
        if (shape.equals("schema")) {
            measure("CLI " + Path.of(args[1]).getFileName(), 10, rounds, () -> {
                try {
                    Main.main(new String[]{args[1], args[2]});
                    return args[2];
                } catch (java.io.IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            return;
        }

        String operation = args[1];
        int size = Integer.parseInt(args[2]);
        if (size < 1) throw new IllegalArgumentException("Size must be positive");
        if (shape.equals("ast")) {
            var root = AstBench.program(42, size);
            System.out.printf("nodes %d%n", AstBench.nodes(root));
            var frozen = TSNodeGraphs.freeze(root);
            if (!frozen.equals(TSNodeGraphs.freeze(frozen.materialize()))) throw new AssertionError("snapshot changed");
            measure(operation, 15, rounds, switch (operation) {
                case "freeze" -> () -> TSNodeGraphs.freeze(root);
                case "materialize" -> frozen::materialize;
                case "copy" -> () -> TSNodeGraphs.copy(root, TSNodeGraphs.Adapter.DEFAULT);
                case "validate" -> () -> { TSNodeGraphs.validate(root); return root; };
                case "pipeline" -> () -> TSNodeGraphs.freeze(root).materialize();
                default -> throw new IllegalArgumentException(operation);
            });
        } else if (shape.equals("metadata")) {
            var root = metadataGraph(size);
            System.out.printf("nodes %d%n", size + 2);
            var frozen = OMNodeGraphs.freeze(root);
            var copy = (OMGraph) frozen.materialize();
            if (!frozen.equals(OMNodeGraphs.freeze(copy))) throw new AssertionError("snapshot changed");
            if (copy.getMemo() != copy.getLinks().get(copy.getNodes().getFirst())) throw new AssertionError("alias lost");
            measure(operation, 15, rounds, switch (operation) {
                case "freeze" -> () -> OMNodeGraphs.freeze(root);
                case "materialize" -> frozen::materialize;
                case "copy" -> () -> OMNodeGraphs.copy(root, OMNodeGraphs.Adapter.DEFAULT);
                case "validate" -> () -> { OMNodeGraphs.validate(root); return root; };
                case "pipeline" -> () -> OMNodeGraphs.freeze(root).materialize();
                default -> throw new IllegalArgumentException(operation);
            });
        } else {
            throw new IllegalArgumentException(shape);
        }
    }

    private static void measure(String name, int warmup, int rounds, Supplier<?> action) {
        var bean = ManagementFactory.getThreadMXBean();
        var allocations = bean instanceof ThreadMXBean extended && extended.isThreadAllocatedMemorySupported()
                ? extended : null;
        if (allocations != null && !allocations.isThreadAllocatedMemoryEnabled()) {
            allocations.setThreadAllocatedMemoryEnabled(true);
        }
        for (int i = 0; i < warmup; i++) sink = action.get();
        long allocated = 0;
        var times = new long[rounds];
        long id = Thread.currentThread().threadId();
        for (int i = 0; i < rounds; i++) {
            long before = allocations == null ? 0 : allocations.getThreadAllocatedBytes(id);
            long start = System.nanoTime();
            sink = action.get();
            times[i] = System.nanoTime() - start;
            if (allocations != null) allocated += allocations.getThreadAllocatedBytes(id) - before;
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "%s: %.3f ms median, %.3f ms p90",
                name, times[rounds / 2] / 1e6, times[(rounds * 9 - 1) / 10] / 1e6);
        if (allocations != null) {
            System.out.printf(Locale.ROOT, ", %.3f MiB allocated/op", allocated / (double) rounds / 1048576);
        }
        System.out.println();
    }

    private static OMGraph metadataGraph(int size) {
        var nodes = OM.Nodes();
        for (int i = 0; i < size; i++) {
            nodes.add(OM.Leaf(List.of("module", "name-" + (i % 2048))));
        }
        var links = new LinkedHashMap<OMLeaf, List<OMLeaf>>();
        for (int i = 0; i < size; i += 4) {
            links.put(nodes.get(i), new ArrayList<>(List.of(nodes.get((i + 1) % size))));
        }
        var root = OM.Graph(nodes, links, new ArrayList<>(List.of(nodes.getFirst())));
        root.setMemo(root.getLinks().get(nodes.getFirst()));
        return root;
    }
}
