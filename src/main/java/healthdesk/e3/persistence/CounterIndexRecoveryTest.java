package healthdesk.e3.persistence;

import healthdesk.e2.processing.PersistenceCoordinator;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class CounterIndexRecoveryTest {

    public static void main(String[] args) throws Exception {

        Path root = Path.of("data", "e3-crash-test", "t20");

        Path walPath = root.resolve("wal.log");
        Path snapshotDirectory = root.resolve("snapshots");

        Map<String, Integer> indexes = new LinkedHashMap<>();
        indexes.put("General", 3);
        indexes.put("Pediatrics", 2);

        // Persist counter indexes.
        PersistenceCoordinator writer =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        writer.persistState(
                new LinkedHashMap<>(),
                new LinkedHashMap<>(),
                indexes
        );

        // Simulate restart with a fresh coordinator.
        PersistenceCoordinator reader =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        PersistenceCoordinator.RecoveredState recovered =
                reader.recover();

        Map<String, Integer> restored =
                recovered.getCounterIndexes();

        if (!indexes.equals(restored)) {
            throw new AssertionError(
                    "Counter indexes were not recovered correctly: "
                            + restored
            );
        }

        System.out.println(
                "E3-T20 PASSED: Counter indexes recovered correctly"
        );
    }
}
