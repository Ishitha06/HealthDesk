
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class SnapshotOnlyRecoveryTest {

    public static void main(String[] args) throws Exception {

        Path directory =
                Path.of("data", "snapshot-only-recovery-tests");

        Path walPath = directory.resolve("wal.log");
        Path snapshotDirectory = directory.resolve("snapshots");

        Files.createDirectories(snapshotDirectory);

        // Start with an empty WAL.
        Files.deleteIfExists(walPath);

        // Prepare state to be saved in the snapshot.
        Map<String, String> originalState = new HashMap<>();

        originalState.put("PATIENT-P101", "Abhinav");
        originalState.put("PATIENT-P102", "Priya");
        originalState.put("PATIENT-P103", "Rohan");

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        // Save snapshot at LSN 3.
        Path snapshotPath =
                snapshotManager.saveSnapshot(3, originalState);

        // Create fresh managers to simulate server restart.
        LSNManager recoveryLSN = new LSNManager();

        WALManager walManager =
                new WALManager(recoveryLSN, walPath);

        RecoveryManager recoveryManager =
                new RecoveryManager(
                        snapshotManager,
                        walManager,
                        recoveryLSN,
                        snapshotPath
                );

        // Recover state using the snapshot only.
        RecoveryResult result = recoveryManager.recover();

        // Verify recovered records.
        if (!result.getRecoveredState().equals(originalState)) {
            throw new AssertionError(
                    "Snapshot-only recovery produced incorrect state."
            );
        }

        // Verify recovered LSN.
        if (result.getRecoveredLSN() != 3) {
            throw new AssertionError(
                    "Incorrect recovered LSN."
            );
        }

        // Verify next LSN continues correctly.
        if (recoveryLSN.nextLSN() != 4) {
            throw new AssertionError(
                    "LSN did not continue from snapshot."
            );
        }

        System.out.println("Recovered state:");
        System.out.println(result.getRecoveredState());

        System.out.println(
                "Recovered LSN: " + result.getRecoveredLSN()
        );

        System.out.println(
                "SNAPSHOT-ONLY RECOVERY TEST PASSED"
        );
    }
}
