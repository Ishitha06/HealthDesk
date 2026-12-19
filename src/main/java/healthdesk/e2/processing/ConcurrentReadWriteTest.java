
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class ConcurrentReadWriteTest {

    private static final int WRITER_THREADS = 5;
    private static final int READER_THREADS = 5;
    private static final int REQUESTS_PER_WRITER = 100;
    private static final int REQUESTS_PER_READER = 100;

    public static void main(String[] args) throws Exception {

        System.out.println("===== CONCURRENT READ/WRITE TEST =====");

        Path testDirectory =
                Files.createTempDirectory("healthdesk-concurrent-test-");

        Path walPath = testDirectory.resolve("wal.log");
        Path snapshotDirectory = testDirectory.resolve("snapshots");

        MemQueue memQueue = new MemQueue(2000, 3);

        ConcurrencyManager concurrencyManager =
                new ConcurrencyManager();

        PersistenceCoordinator persistenceCoordinator =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        RequestProcessor processor =
                new RequestProcessor(
                        concurrencyManager,
                        memQueue,
                        persistenceCoordinator
                );

        String initialResponse =
                processor.process(
                        "REGISTER|P-INITIAL|Initial Patient|General"
                );

        System.out.println("Initial registration: " + initialResponse);

        if (!initialResponse.startsWith("SUCCESS")) {
            throw new IllegalStateException(
                    "Initial registration failed: " + initialResponse
            );
        }

        ExecutorService executor = Executors.newFixedThreadPool(
                WRITER_THREADS + READER_THREADS
        );

        CountDownLatch startSignal = new CountDownLatch(1);

        AtomicInteger successfulRegistrations = new AtomicInteger();
        AtomicInteger successfulReads = new AtomicInteger();
        AtomicInteger failedRequests = new AtomicInteger();

        try {

            for (int thread = 0; thread < WRITER_THREADS; thread++) {

                final int threadId = thread;

                executor.submit(() -> {
                    try {
                        startSignal.await();

                        for (int i = 0; i < REQUESTS_PER_WRITER; i++) {

                            String patientId =
                                    "P-" + threadId + "-" + i;

                            String request =
                                    "REGISTER|" + patientId
                                            + "|Patient" + i
                                            + "|General";

                            String response = processor.process(request);

                            if (response.startsWith("SUCCESS")) {
                                successfulRegistrations.incrementAndGet();
                            } else {
                                failedRequests.incrementAndGet();
                                System.out.println("Writer error: " + response);
                            }
                        }

                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        failedRequests.incrementAndGet();
                    }
                });
            }

            for (int thread = 0; thread < READER_THREADS; thread++) {

                executor.submit(() -> {
                    try {
                        startSignal.await();

                        for (int i = 0; i < REQUESTS_PER_READER; i++) {

                            String response =
                                    processor.process("STATUS|General");

                            if (response.startsWith("SUCCESS")) {
                                successfulReads.incrementAndGet();
                            } else {
                                failedRequests.incrementAndGet();
                                System.out.println("Reader error: " + response);
                            }
                        }

                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        failedRequests.incrementAndGet();
                    }
                });
            }

            startSignal.countDown();
            executor.shutdown();

            if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                executor.shutdownNow();
                throw new IllegalStateException(
                        "Concurrent test timed out"
                );
            }

            String finalStatus =
                    processor.process("STATUS|General");

            int expectedRegistrations =
                    WRITER_THREADS * REQUESTS_PER_WRITER;

            int expectedTotalPatients = expectedRegistrations + 1;

            System.out.println("\n===== TEST RESULTS =====");
            System.out.println("Writer threads: " + WRITER_THREADS);
            System.out.println("Reader threads: " + READER_THREADS);
            System.out.println(
                    "Successful registrations: "
                            + successfulRegistrations.get()
            );
            System.out.println(
                    "Successful status reads: " + successfulReads.get()
            );
            System.out.println("Failed requests: " + failedRequests.get());

            System.out.println("\nFinal queue status:");
            System.out.println(finalStatus);

            System.out.println("\n===== VALIDATION =====");

            boolean passed =
                    successfulRegistrations.get() == expectedRegistrations
                            && successfulReads.get()
                            == READER_THREADS * REQUESTS_PER_READER
                            && failedRequests.get() == 0
                            && finalStatus.contains(
                            "Last issued token: " + expectedTotalPatients
                    )
                            && finalStatus.contains(
                            "Waiting count: " + expectedTotalPatients
                    );

            if (passed) {
                System.out.println(
                        "PASS: Concurrent reads and writes completed safely."
                );
            } else {
                System.out.println(
                        "FAIL: Concurrent read/write validation failed."
                );
            }

        } finally {
            executor.shutdownNow();
        }
    }
}
