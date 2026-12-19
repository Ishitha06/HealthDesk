
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class RecoveryIdempotencyTest {

    public static void main(String[] args) throws Exception {

        Path directory = Path.of("data", "recovery-idempotency-tests");
        Path walPath = directory.resolve("wal.log");
        Path snapshotDirectory = directory.resolve("snapshots");

        // Create isolated test directories.
        Files.createDirectories(directory);
        Files.createDirectories(snapshotDirectory);

        // Clear only this test's existing WAL and snapshot.
        Files.deleteIfExists(walPath);
        Files.deleteIfExists(
                snapshotDirectory.resolve("snapshot-2.snap")
        );

        // Initialize WAL manager.
        LSNManager writeLSNManager = new LSNManager();

        WALManager writeWALManager =
                new WALManager(writeLSNManager, walPath);

        // Write initial patient records.
        writeWALManager.append(
                WALRecord.Operation.PUT,
                "PATIENT-P101",
                "Abhinav"
        );

        writeWALManager.append(
                WALRecord.Operation.PUT,
                "PATIENT-P102",
                "Priya"
        );

        // Prepare snapshot state.
        Map<String, String> snapshotState = new HashMap<>();

        snapshotState.put("PATIENT-P101", "Abhinav");
        snapshotState.put("PATIENT-P102", "Priya");

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        // Save snapshot and obtain its actual path.
        Path snapshotPath =
                snapshotManager.saveSnapshot(2, snapshotState);

        // Append an update after the snapshot.
        writeWALManager.append(
                WALRecord.Operation.PUT,
                "PATIENT-P101",
                "Updated Abhinav"
        );

        // First recovery.
        LSNManager firstLSNManager = new LSNManager();

        WALManager firstWALManager =
                new WALManager(firstLSNManager, walPath);

        RecoveryManager firstRecoveryManager =
                new RecoveryManager(
                        snapshotManager,
                        firstWALManager,
                        firstLSNManager,
                        snapshotPath
                );

        RecoveryResult firstResult =
                firstRecoveryManager.recover();

        // Second recovery using fresh manager instances.
        LSNManager secondLSNManager = new LSNManager();

        WALManager secondWALManager =
                new WALManager(secondLSNManager, walPath);

        RecoveryManager secondRecoveryManager =
                new RecoveryManager(
                        snapshotManager,
                        secondWALManager,
                        secondLSNManager,
                        snapshotPath
                );

        RecoveryResult secondResult =
                secondRecoveryManager.recover();

        // Verify both recovered states are identical.
        if (!firstResult.getRecoveredState()
                .equals(secondResult.getRecoveredState())) {

            throw new AssertionError(
                    "Recovered states are different."
            );
        }

        // Verify both recovered LSN values are identical.
        if (firstResult.getRecoveredLSN()
                != secondResult.getRecoveredLSN()) {

            throw new AssertionError(
                    "Recovered LSN values are different."
            );
        }

        // Verify the post-snapshot WAL update.
        if (!"Updated Abhinav".equals(
                firstResult.getRecoveredState()
                        .get("PATIENT-P101"))) {

            throw new AssertionError(
                    "Post-snapshot WAL update was not recovered."
            );
        }

        // Verify the second snapshot record.
        if (!"Priya".equals(
                firstResult.getRecoveredState()
                        .get("PATIENT-P102"))) {

            throw new AssertionError(
                    "Snapshot patient record was not recovered."
            );
        }

        // Verify that new LSN allocation continues from 3.
        if (secondLSNManager.nextLSN() != 4) {

            throw new AssertionError(
                    "LSN did not continue from recovered value."
            );
        }

        System.out.println(
                "First recovered LSN: "
                        + firstResult.getRecoveredLSN()
        );

        System.out.println(
                "Second recovered LSN: "
                        + secondResult.getRecoveredLSN()
        );

        System.out.println(
                "Recovered state: "
                        + firstResult.getRecoveredState()
        );

        System.out.println(
                "RECOVERY IDEMPOTENCY TEST PASSED"
        );
    }
}
