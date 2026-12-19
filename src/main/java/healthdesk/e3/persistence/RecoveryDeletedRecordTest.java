
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class RecoveryDeletedRecordTest {

    public static void main(String[] args) throws Exception {

        Path directory =
                Path.of("data", "recovery-deleted-record-tests");

        Path walPath = directory.resolve("wal.log");
        Path snapshotDirectory = directory.resolve("snapshots");

        Files.createDirectories(snapshotDirectory);

        // Clear only this test's existing files.
        Files.deleteIfExists(walPath);
        Files.deleteIfExists(
                snapshotDirectory.resolve("snapshot-3.snap")
        );

        // Create initial snapshot state.
        Map<String, String> originalState = new HashMap<>();

        originalState.put("PATIENT-P101", "Abhinav");
        originalState.put("PATIENT-P102", "Priya");
        originalState.put("PATIENT-P103", "Rohan");

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        Path snapshotPath =
                snapshotManager.saveSnapshot(3, originalState);

        // Simulate deletion after the snapshot.
        LSNManager writerLSN = new LSNManager(3);

        WALManager writer =
                new WALManager(writerLSN, walPath);

        writer.append(
                WALRecord.Operation.DELETE,
                "PATIENT-P102",
                null
        );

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

        RecoveryResult result = recoveryManager.recover();

        Map<String, String> recoveredState =
                result.getRecoveredState();

        // Verify remaining patients.
        if (!"Abhinav".equals(
                recoveredState.get("PATIENT-P101"))) {
            throw new AssertionError("P101 recovery failed.");
        }

        if (!"Rohan".equals(
                recoveredState.get("PATIENT-P103"))) {
            throw new AssertionError("P103 recovery failed.");
        }

        // Verify deleted patient is absent.
        if (recoveredState.containsKey("PATIENT-P102")) {
            throw new AssertionError(
                    "Deleted patient P102 was incorrectly restored."
            );
        }

        // Verify recovered LSN.
        if (result.getRecoveredLSN() != 4) {
            throw new AssertionError(
                    "Incorrect recovered LSN."
            );
        }

        // Verify next LSN.
        if (recoveryLSN.nextLSN() != 5) {
            throw new AssertionError(
                    "LSN did not advance correctly."
            );
        }

        System.out.println("Recovered state:");
        System.out.println(recoveredState);

        System.out.println(
                "Recovered LSN: " + result.getRecoveredLSN()
        );

        System.out.println(
                "RECOVERY DELETED RECORD TEST PASSED"
        );
    }
}
