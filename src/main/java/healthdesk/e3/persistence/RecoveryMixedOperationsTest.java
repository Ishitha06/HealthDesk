
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class RecoveryMixedOperationsTest {

    public static void main(String[] args) throws Exception {

        Path directory =
                Path.of("data", "recovery-mixed-operations-tests");

        Path walPath = directory.resolve("wal.log");
        Path snapshotDirectory = directory.resolve("snapshots");

        Files.createDirectories(snapshotDirectory);

        // Clear previous files belonging to this test.
        Files.deleteIfExists(walPath);
        Files.deleteIfExists(
                snapshotDirectory.resolve("snapshot-0.snap")
        );

        // Create WAL manager.
        LSNManager writerLSN = new LSNManager();

        WALManager writer =
                new WALManager(writerLSN, walPath);

        // Perform mixed operations.
        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P101",
                "Abhinav"
        );

        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P102",
                "Priya"
        );

        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P103",
                "Rohan"
        );

        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P101",
                "Updated Abhinav"
        );

        writer.append(
                WALRecord.Operation.DELETE,
                "PATIENT-P102",
                null
        );

        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P104",
                "Ishitha"
        );

        writer.append(
                WALRecord.Operation.DELETE,
                "PATIENT-P103",
                null
        );

        // Create an empty snapshot at LSN 0.
        Map<String, String> emptyState = new HashMap<>();

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        Path snapshotPath =
                snapshotManager.saveSnapshot(0, emptyState);

        // Simulate server restart.
        LSNManager recoveryLSN = new LSNManager();

        WALManager reader =
                new WALManager(recoveryLSN, walPath);

        RecoveryManager recoveryManager =
                new RecoveryManager(
                        snapshotManager,
                        reader,
                        recoveryLSN,
                        snapshotPath
                );

        // Recover all operations.
        RecoveryResult result = recoveryManager.recover();

        // Define expected final state.
        Map<String, String> expectedState = new HashMap<>();

        expectedState.put("PATIENT-P101", "Updated Abhinav");
        expectedState.put("PATIENT-P104", "Ishitha");

        // Verify recovered state.
        if (!result.getRecoveredState().equals(expectedState)) {
            throw new AssertionError(
                    "Mixed operation recovery produced incorrect state."
            );
        }

        // Verify deleted records remain absent.
        if (result.getRecoveredState().containsKey("PATIENT-P102")
                || result.getRecoveredState().containsKey("PATIENT-P103")) {

            throw new AssertionError(
                    "Deleted records were incorrectly restored."
            );
        }

        // Verify final LSN.
        if (result.getRecoveredLSN() != 7) {
            throw new AssertionError(
                    "Incorrect recovered LSN."
            );
        }

        // Verify next LSN.
        if (recoveryLSN.nextLSN() != 8) {
            throw new AssertionError(
                    "LSN did not advance correctly."
            );
        }

        System.out.println("Recovered state:");
        System.out.println(result.getRecoveredState());

        System.out.println(
                "Recovered LSN: " + result.getRecoveredLSN()
        );

        System.out.println(
                "RECOVERY MIXED OPERATIONS TEST PASSED"
        );
    }
}
