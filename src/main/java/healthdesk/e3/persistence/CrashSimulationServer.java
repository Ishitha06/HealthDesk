
package healthdesk.e3.persistence;

import healthdesk.e1.MemQueue;
import healthdesk.e2.processing.ConcurrencyManager;
import healthdesk.e2.processing.PersistenceCoordinator;
import healthdesk.e2.processing.RequestProcessor;
import healthdesk.e4.networking.CounterConnectionHandler;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class CrashSimulationServer {

    public static void main(String[] args) throws Exception {

        int port = args.length > 0
                ? Integer.parseInt(args[0])
                : 18080;

        Path basePath = Paths.get(
                "data", "e3-crash-test", "t17"
        );

        Path walPath = basePath.resolve("wal.log");
        Path snapshotPath = basePath.resolve("snapshots");

        PersistenceCoordinator persistence =
                new PersistenceCoordinator(walPath, snapshotPath);

        RequestProcessor processor = new RequestProcessor(
                new ConcurrencyManager(),
                new MemQueue(),
                persistence
        );

        if (!Files.exists(walPath) || Files.size(walPath) == 0) {

            System.out.println("Preparing E3-T17 test data...");

            String first = processor.process(
                    "REGISTER|T17-P001|Crash Test Patient One|General"
            );
            System.out.println("Before snapshot: " + first);

            processor.createSnapshot();
            System.out.println("Snapshot created.");

            String second = processor.process(
                    "REGISTER|T17-P002|Crash Test Patient Two|General"
            );
            System.out.println("After snapshot: " + second);

        } else {
            System.out.println(
                    "Existing test data found. Startup recovery completed."
            );
        }

        CounterConnectionHandler server =
                new CounterConnectionHandler(port, processor);

        Runtime.getRuntime().addShutdownHook(
                new Thread(() -> {
                    System.out.println("Stopping isolated test server...");
                    try {
                        server.stop();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                })
        );

        System.out.println(
                "HealthDesk crash-test server PID: "
                        + ProcessHandle.current().pid()
        );
        System.out.println("Using isolated WAL: " + walPath);
        System.out.println("Using isolated snapshots: " + snapshotPath);

        server.start();
    }
}
