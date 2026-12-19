package healthdesk.e3.persistence;

import healthdesk.e2.processing.PersistenceCoordinator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class SnapshotFallbackTest {

    public static void main(String[] args) throws Exception {

        Path root = Path.of("data", "e3-crash-test", "t13");
        Path walPath = root.resolve("wal.log");
        Path snapshotDirectory = root.resolve("snapshots");

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        // Create an older valid snapshot.
        snapshotManager.saveSnapshot(
                1,
                Map.of("HEALTHDESK_STATE_V1", "HEALTHDESK_STATE_V2\n")
        );

        // Create a newer snapshot with invalid HealthDesk state.
        snapshotManager.saveSnapshot(
                2,
                Map.of("HEALTHDESK_STATE_V1", "INVALID_STATE")
        );

        // Recover using a fresh persistence coordinator.
        PersistenceCoordinator coordinator =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        PersistenceCoordinator.RecoveredState recovered =
                coordinator.recover();

        if (recovered.getRecoveredLSN() != 1) {
            throw new AssertionError(
                    "Older valid snapshot was not selected"
            );
        }

        if (!recovered.getPatients().isEmpty()
                || !recovered.getQueues().isEmpty()) {
            throw new AssertionError(
                    "Unexpected records in recovered state"
            );
        }

        System.out.println(
                "E3-T13 PASSED: Older valid snapshot selected"
        );
    }
}

