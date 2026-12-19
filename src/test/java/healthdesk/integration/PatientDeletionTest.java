
package healthdesk.integration;

import healthdesk.e2.processing.RequestProcessor;
import healthdesk.e2.processing.ConcurrencyManager;
import healthdesk.e2.processing.PersistenceCoordinator;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public class PatientDeletionTest {

    private static void checkSuccess(
            String response, String operation) {

        if (response == null || !response.startsWith("SUCCESS|")) {
            throw new AssertionError(
                    operation + " failed. Response: " + response
            );
        }

        System.out.println("[PASS] " + operation);
    }

    private static void check(
            boolean condition, String message) {

        if (!condition) {
            throw new AssertionError(message);
        }

        System.out.println("[PASS] " + message);
    }

    private static RequestProcessor createProcessor(
            Path walPath, Path snapshotDirectory) {

        return new RequestProcessor(
                new ConcurrencyManager(),
                new MemQueue(),
                new PersistenceCoordinator(
                        walPath, snapshotDirectory
                )
        );
    }

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-delete-test-");

        Path walPath = testDirectory.resolve("wal.log");
        Path snapshotDirectory =
                testDirectory.resolve("snapshots");

        try {
            System.out.println("HealthDesk Patient Deletion Test");
            System.out.println("---------------------------------");

            RequestProcessor processor =
                    createProcessor(walPath, snapshotDirectory);

            // Register three patients.
            checkSuccess(
                    processor.process("REGISTER|P101|Ananya|General"),
                    "Register P101"
            );

            checkSuccess(
                    processor.process("REGISTER|P102|Ishitha|General"),
                    "Register P102"
            );

            checkSuccess(
                    processor.process("REGISTER|P103|Sonika|General"),
                    "Register P103"
            );

            // Verify initial waiting count.
            String initialStatus =
                    processor.process("STATUS|General");

            check(
                    initialStatus.contains("Waiting count: 3"),
                    "Initial waiting count is 3"
            );

            // Delete the second patient.
            checkSuccess(
                    processor.process("DELETE|P102"),
                    "Delete waiting patient P102"
            );

            // Verify waiting count decreases.
            String updatedStatus =
                    processor.process("STATUS|General");

            check(
                    updatedStatus.contains("Waiting count: 2"),
                    "Waiting count decreases to 2"
            );

            // Verify deleted patient is absent from E2 persistence state.
            PersistenceCoordinator coordinator =
                    new PersistenceCoordinator(
                            walPath, snapshotDirectory
                    );

            PersistenceCoordinator.RecoveredState state =
                    coordinator.recover();

            check(
                    !state.getPatients().containsKey("P102"),
                    "Deleted patient is absent from recovered state"
            );

            // Verify the next token skips deleted token 2.
            checkSuccess(
                    processor.process("NEXT_TOKEN|General"),
                    "Advance serving token"
            );

            String nextStatus =
                    processor.process("STATUS|General");

            check(
                    nextStatus.contains("Serving token: 1"),
                    "Serving token advances to existing token 1"
            );

            // Verify duplicate deletion is rejected.
            String duplicateDelete =
                    processor.process("DELETE|P102");

            check(
                    duplicateDelete.startsWith("ERROR|"),
                    "Deleting an already deleted patient is rejected"
            );

            // Verify the next existing token is served.
            checkSuccess(
                    processor.process("NEXT_TOKEN|General"),
                    "Advance to token 3 after deleted token 2"
            );

            String finalStatus =
                    processor.process("STATUS|General");

            check(
                    finalStatus.contains("Serving token: 3"),
                    "Deleted token 2 is skipped"
            );

            check(
                    finalStatus.contains("Waiting count: 0"),
                    "Waiting count reaches zero"
            );

            // Restart and verify deletion remains permanent.
            processor = null;

            RequestProcessor recoveredProcessor =
                    createProcessor(walPath, snapshotDirectory);

            check(
                    recoveredProcessor.process("DELETE|P102")
                            .startsWith("ERROR|"),
                    "Deleted patient remains absent after restart"
            );

            PersistenceCoordinator.RecoveredState recoveredState =
                    new PersistenceCoordinator(
                            walPath, snapshotDirectory
                    ).recover();

            PatientRecord deletedPatient =
                    recoveredState.getPatients().get("P102");

            check(
                    deletedPatient == null,
                    "P102 is not restored after restart"
            );

            checkSuccess(
                    recoveredProcessor.process("STATUS|General"),
                    "Queue remains accessible after recovery"
            );

            System.out.println("---------------------------------");
            System.out.println("ALL PATIENT DELETION TESTS PASSED");

        } finally {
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

