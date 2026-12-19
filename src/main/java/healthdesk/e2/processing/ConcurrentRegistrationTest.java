
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ConcurrentRegistrationTest {

    private static final int THREAD_COUNT = 10;
    private static final int REQUESTS_PER_THREAD = 100;

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-concurrent-registration-");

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

        ExecutorService executor =
                Executors.newFixedThreadPool(THREAD_COUNT);

        CountDownLatch startSignal = new CountDownLatch(1);

        List<Future<String>> results = new ArrayList<>();

        Set<String> generatedTokens = new HashSet<>();

        int successfulRegistrations = 0;
        int failedRegistrations = 0;

        Pattern tokenPattern =
                Pattern.compile("Token: ([^|]+)");

        System.out.println("===== CONCURRENT REGISTRATION TEST =====");
        System.out.println("Threads: " + THREAD_COUNT);
        System.out.println("Requests per thread: " + REQUESTS_PER_THREAD);
        System.out.println("Total requests: "
                + (THREAD_COUNT * REQUESTS_PER_THREAD));

        try {

            for (int thread = 0; thread < THREAD_COUNT; thread++) {

                final int threadNumber = thread;

                for (int request = 0;
                     request < REQUESTS_PER_THREAD;
                     request++) {

                    final int requestNumber = request;

                    Future<String> future = executor.submit(() -> {

                        startSignal.await();

                        String patientId =
                                "P-" + threadNumber + "-" + requestNumber;

                        String requestMessage =
                                "REGISTER|" + patientId
                                        + "|Patient" + patientId
                                        + "|General";

                        return processor.process(requestMessage);
                    });

                    results.add(future);
                }
            }

            System.out.println("\nStarting concurrent requests...");
            startSignal.countDown();

            for (Future<String> future : results) {

                String response = future.get();

                if (response.startsWith("SUCCESS")) {

                    successfulRegistrations++;

                    Matcher matcher =
                            tokenPattern.matcher(response);

                    if (matcher.find()) {
                        generatedTokens.add(matcher.group(1));
                    }

                } else {

                    failedRegistrations++;
                    System.out.println("FAILED: " + response);
                }
            }

            System.out.println("\n===== RESULTS =====");
            System.out.println(
                    "Successful registrations: " + successfulRegistrations);
            System.out.println(
                    "Failed registrations: " + failedRegistrations);
            System.out.println(
                    "Unique tokens generated: " + generatedTokens.size());

            System.out.println("\n===== FINAL QUEUE STATUS =====");

            String queueStatus = processor.process("STATUS|General");
            System.out.println(queueStatus);

            boolean correctQueueState =
                    queueStatus.contains("Last issued token: 1000")
                            && queueStatus.contains("Waiting count: 1000");

            boolean passed =
                    successfulRegistrations == 1000
                            && failedRegistrations == 0
                            && generatedTokens.size() == 1000
                            && correctQueueState;

            System.out.println("\n===== TEST RESULT =====");

            if (passed) {
                System.out.println(
                        "PASS: All 1000 registrations succeeded "
                                + "with unique tokens and correct queue state.");
            } else {
                System.out.println(
                        "FAIL: Concurrency requirements not satisfied.");
                System.exit(1);
            }

        } finally {

            startSignal.countDown();
            executor.shutdown();

            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        }
    }
}
