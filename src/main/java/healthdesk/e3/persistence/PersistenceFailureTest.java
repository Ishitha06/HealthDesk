package healthdesk.e3.persistence;

import healthdesk.e1.MemQueue;
import healthdesk.e2.processing.ConcurrencyManager;
import healthdesk.e2.processing.PersistenceCoordinator;
import healthdesk.e2.processing.RequestProcessor;

import java.nio.file.Path;
import java.nio.file.Paths;

public class PersistenceFailureTest {

    public static void main(String[] args) {

        Path base = Paths.get("data", "e3-crash-test", "t24");

        Path walPath = base.resolve("wal-blocker").resolve("wal.log");
        Path snapshotPath = base.resolve("snapshots");

        PersistenceCoordinator coordinator =
                new PersistenceCoordinator(walPath, snapshotPath);

        RequestProcessor processor = new RequestProcessor(
                new ConcurrencyManager(),
                new MemQueue(),
                coordinator
        );

        String firstResponse =
                processor.process("REGISTER|P-T24|Test Patient|General");

        if (!firstResponse.contains("Persistence failure")) {
            throw new AssertionError(
                    "Expected persistence error, received: " + firstResponse
            );
        }

        if (firstResponse.contains("SUCCESS")) {
            throw new AssertionError(
                    "Failed persistence returned a success response"
            );
        }

        String secondResponse =
                processor.process("REGISTER|P-T24|Test Patient|General");

        if (!secondResponse.contains("Persistence failure")) {
            throw new AssertionError(
                    "Patient appears committed despite failed persistence: "
                            + secondResponse
            );
        }

        System.out.println("First registration: persistence error returned");
        System.out.println("Second registration: no duplicate-patient response");
        System.out.println("No false success response returned");
        System.out.println("E3-T24 PASSED: Persistence failure handling");
    }
}
