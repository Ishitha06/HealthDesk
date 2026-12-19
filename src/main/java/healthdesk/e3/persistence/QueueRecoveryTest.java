package healthdesk.e3.persistence;

import healthdesk.e1.model.QueueRecord;
import healthdesk.e2.processing.PersistenceCoordinator;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class QueueRecoveryTest {

    public static void main(String[] args) throws Exception {

        Path root = Path.of("data", "e3-crash-test", "t19");

        Path walPath = root.resolve("wal.log");
        Path snapshotDirectory = root.resolve("snapshots");

        Map<String, QueueRecord> queues = new LinkedHashMap<>();

        QueueRecord original = new QueueRecord(
                "QUEUE-OPD", "General", 3, 10, 7, 4
        );

        queues.put("QUEUE-OPD", original);

        // Persist queue state.
        PersistenceCoordinator writer =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        writer.persistState(
                new LinkedHashMap<>(),
                queues,
                new LinkedHashMap<>()
        );

        // Simulate restart using a fresh coordinator.
        PersistenceCoordinator reader =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        PersistenceCoordinator.RecoveredState recovered =
                reader.recover();

        QueueRecord restored =
                recovered.getQueues().get("QUEUE-OPD");

        if (restored == null) {
            throw new AssertionError("Queue record was not recovered");
        }

        if (!"QUEUE-OPD".equals(restored.getQueueId())
                || !"General".equals(restored.getDepartment())
                || restored.getServingToken() != 3
                || restored.getLastIssuedToken() != 10
                || restored.getWaitingCount() != 7
                || restored.getActiveCounters() != 4) {
            throw new AssertionError("Recovered queue fields are incorrect");
        }

        System.out.println(
                "E3-T19 PASSED: Queue record recovered correctly"
        );
    }
}
