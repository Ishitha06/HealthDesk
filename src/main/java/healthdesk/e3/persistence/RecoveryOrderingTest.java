
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class RecoveryOrderingTest {

    public static void main(String[] args) throws Exception {

        Path directory = Path.of("data", "recovery-order-tests");
        Files.createDirectories(directory);

        Path walPath = directory.resolve("ordering-test.log");
        Path snapshotPath = directory.resolve("snapshot-5.snap");

        Files.deleteIfExists(walPath);
        Files.deleteIfExists(snapshotPath);

        // Create a snapshot containing state through LSN 5.
        Map<String, String> snapshotState = new HashMap<>();
        snapshotState.put("PATIENT-P101", "Abhinav");
        snapshotState.put("PATIENT-P102", "Original");

        SnapshotManager snapshotManager =
                new SnapshotManager(directory);

        snapshotManager.saveSnapshot(5, snapshotState);

        // Deliberately write LSN 7 before LSN 6.
        String walContents =
                "7|PUT|UEFUSUVOVC1QMTAx|UHJpeWE=\n"
                        + "6|PUT|UEFUSUVOVC1QMTAy|VXBkYXRlZA==\n";

        Files.writeString(walPath, walContents);

        LSNManager lsnManager = new LSNManager();
        WALManager walManager = new WALManager(lsnManager, walPath);

        RecoveryManager recoveryManager = new RecoveryManager(
                snapshotManager,
                walManager,
                lsnManager,
                snapshotPath
        );

        RecoveryResult result = recoveryManager.recover();

        System.out.println("Recovered state:");
        result.getRecoveredState().forEach(
                (key, value) ->
                        System.out.println(key + " -> " + value)
        );

        System.out.println("Recovered LSN: " + result.getRecoveredLSN());

        if (!"Priya".equals(
                result.getRecoveredState().get("PATIENT-P101"))) {
            throw new AssertionError("LSN 7 update was not applied.");
        }

        if (!"Original".equals(
                result.getRecoveredState().get("PATIENT-P102"))) {
            throw new AssertionError("Unexpected LSN 6 replay.");
        }

        if (result.getRecoveredLSN() != 7) {
            throw new AssertionError("Incorrect recovered LSN.");
        }

        System.out.println(
                "OBSERVED: LSN 6 was skipped after LSN 7.");
        System.out.println("RECOVERY ORDERING TEST COMPLETED");
    }
}
