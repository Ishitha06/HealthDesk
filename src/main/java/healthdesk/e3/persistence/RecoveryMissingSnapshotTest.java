
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class RecoveryMissingSnapshotTest {

    public static void main(String[] args) throws Exception {

        Path directory =
                Path.of("data", "recovery-missing-snapshot-tests");

        Path walPath = directory.resolve("wal.log");
        Path snapshotDirectory = directory.resolve("snapshots");
        Path missingSnapshot = snapshotDirectory.resolve("missing.snap");

        Files.createDirectories(snapshotDirectory);

        // Ensure the configured snapshot does not exist.
        Files.deleteIfExists(missingSnapshot);
        Files.deleteIfExists(walPath);

        // Write patient records to WAL.
        LSNManager writerLSN = new LSNManager();

        WALManager writer =
                new WALManager(writerLSN, walPath);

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

        // Simulate server restart.
        LSNManager recoveryLSN = new LSNManager();

        WALManager reader =
                new WALManager(recoveryLSN, walPath);

        SnapshotManager snapshotManager =
                new SnapshotManager(snapshotDirectory);

        RecoveryManager recoveryManager =
                new RecoveryManager(
                        snapshotManager,
                        reader,
                        recoveryLSN,
                        missingSnapshot
                );

        // Recover without a snapshot.
        RecoveryResult result = recoveryManager.recover();

        // Expected state from WAL.
        Map<String, String> expectedState = new HashMap<>();

        expectedState.put("PATIENT-P101", "Abhinav");
        expectedState.put("PATIENT-P102", "Priya");

        if (!result.getRecoveredState().equals(expectedState)) {
            throw new AssertionError(
                    "WAL recovery with missing snapshot failed."
            );
        }

        if (result.getRecoveredLSN() != 2) {
            throw new AssertionError(
                    "Incorrect recovered LSN."
            );
        }

        if (recoveryLSN.nextLSN() != 3) {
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
                "RECOVERY MISSING SNAPSHOT TEST PASSED"
        );
    }
}
