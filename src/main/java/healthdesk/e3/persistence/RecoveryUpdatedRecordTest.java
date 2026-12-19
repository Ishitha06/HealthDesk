
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class RecoveryUpdatedRecordTest {

    public static void main(String[] args) throws Exception {

        Path directory =
                Path.of("data", "recovery-updated-record-tests");

        Path walPath = directory.resolve("wal.log");
        Path snapshotDirectory = directory.resolve("snapshots");

        Files.createDirectories(snapshotDirectory);

        // Clear only this test's previous files.
        Files.deleteIfExists(walPath);
        Files.deleteIfExists(
                snapshotDirectory.resolve("snapshot-1.snap")
        );

        // Create initial patient state.
        Map<String, String> initialState = new HashMap<>();
        initialState.put("PATIENT-P101", "Abhinav");

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        // Save the initial state at LSN 1.
        Path snapshotPath =
                snapshotManager.saveSnapshot(1, initialState);

        // Create WAL manager starting from snapshot LSN.
        LSNManager writerLSN = new LSNManager(1);

        WALManager writer =
                new WALManager(writerLSN, walPath);

        // Perform two updates after the snapshot.
        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P101",
                "Abhishek"
        );

        writer.append(
                WALRecord.Operation.PUT,
                "PATIENT-P101",
                "Ishitha"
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

        // Recover snapshot and replay newer WAL updates.
        RecoveryResult result = recoveryManager.recover();

        Map<String, String> recoveredState =
                result.getRecoveredState();

        // Verify the latest update is recovered.
        if (!"Ishitha".equals(
                recoveredState.get("PATIENT-P101"))) {

            throw new AssertionError(
                    "Latest patient update was not recovered."
            );
        }

        // Verify recovered LSN.
        if (result.getRecoveredLSN() != 3) {
            throw new AssertionError(
                    "Incorrect recovered LSN."
            );
        }

        // Verify next LSN.
        if (recoveryLSN.nextLSN() != 4) {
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
                "RECOVERY UPDATED RECORD TEST PASSED"
        );
    }
}
