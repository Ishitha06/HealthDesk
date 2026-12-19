
package healthdesk.integration;

import healthdesk.e2.processing.RequestProcessor;
import healthdesk.e2.processing.ConcurrencyManager;
import healthdesk.e2.processing.PersistenceCoordinator;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public class PersistenceIntegrationTest {

    private static void checkSuccess(String response, String operation) {
        if (response == null || !response.startsWith("SUCCESS|")) {
            throw new AssertionError(
                    operation + " failed. Response: " + response
            );
        }

        System.out.println("[PASS] " + operation + ": " + response);
    }

    private static RequestProcessor createProcessor(
            Path walPath,
            Path snapshotDirectory) {

        PersistenceCoordinator coordinator =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        return new RequestProcessor(
                new ConcurrencyManager(),
                new MemQueue(),
                coordinator
        );
    }

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-e3-test-");

        Path walPath = testDirectory.resolve("wal.log");
        Path snapshotDirectory =
                testDirectory.resolve("snapshots");

        try {
            System.out.println("HealthDesk E2-E3 Integration Test");
            System.out.println("---------------------------------");

            // Start the processor with fresh storage.
            RequestProcessor processor =
                    createProcessor(walPath, snapshotDirectory);

            // Register the first patient.
            checkSuccess(
                    processor.process(
                            "REGISTER|P101|Abhishek|General"
                    ),
                    "Register patient P101"
            );

            // Save the current state in a snapshot.
            Path snapshot = processor.createSnapshot();

            if (!Files.exists(snapshot)) {
                throw new AssertionError("Snapshot file was not created");
            }

            System.out.println("[PASS] Snapshot created: " + snapshot);

            // Register another patient after the snapshot.
            checkSuccess(
                    processor.process(
                            "REGISTER|P102|Rahul|General"
                    ),
                    "Register patient P102 after snapshot"
            );

            String statusBeforeRestart =
                    processor.process("STATUS|General");

            checkSuccess(statusBeforeRestart, "Read queue before restart");

            // Create a new processor to simulate a server restart.
            processor = null;

            RequestProcessor recoveredProcessor =
                    createProcessor(walPath, snapshotDirectory);

            System.out.println("[PASS] Processor restarted");

            // Check whether the snapshot and later WAL records were recovered.
            String statusAfterRestart =
                    recoveredProcessor.process("STATUS|General");

            checkSuccess(statusAfterRestart, "Read recovered queue");

            if (!statusBeforeRestart.equals(statusAfterRestart)) {
                throw new AssertionError(
                        "Recovered queue does not match the previous state.\n"
                                + "Before: " + statusBeforeRestart + "\n"
                                + "After: " + statusAfterRestart
                );
            }

            System.out.println("[PASS] Snapshot and WAL recovery verified");

            // Update a patient after recovery.
            checkSuccess(
                    recoveredProcessor.process(
                            "UPDATE|P101|NAME|AbhishekKumar"
                    ),
                    "Update recovered patient P101"
            );

            // Restart again and check whether the update was saved.
            recoveredProcessor = null;

            RequestProcessor finalProcessor =
                    createProcessor(walPath, snapshotDirectory);

            PersistenceCoordinator finalCoordinator =
                    new PersistenceCoordinator(walPath, snapshotDirectory);

            PersistenceCoordinator.RecoveredState finalState =
                    finalCoordinator.recover();

            PatientRecord recoveredPatient =
                    finalState.getPatients().get("P101");

            if (recoveredPatient == null) {
                throw new AssertionError(
                        "Patient P101 was not recovered after restart"
                );
            }

            if (!"AbhishekKumar".equals(recoveredPatient.getName())) {
                throw new AssertionError(
                        "Updated patient name was not recovered. Actual: "
                                + recoveredPatient.getName()
                );
            }

            System.out.println(
                    "[PASS] Updated patient data recovered after restart"
            );

            checkSuccess(
                    finalProcessor.process(
                            "UPDATE|P101|NAME|FinalVerification"
                    ),
                    "Process request after second restart"
            );

            System.out.println("---------------------------------");
            System.out.println("ALL INTEGRATION CHECKS PASSED");

        } finally {
            // Remove the temporary test files.
            if (Files.exists(testDirectory)) {
                try (var paths = Files.walk(testDirectory)) {
                    paths.sorted(Comparator.reverseOrder())
                            .forEach(path -> {
                                try {
                                    Files.deleteIfExists(path);
                                } catch (Exception e) {
                                    throw new RuntimeException(e);
                                }
                            });
                }
            }
        }
    }
}

