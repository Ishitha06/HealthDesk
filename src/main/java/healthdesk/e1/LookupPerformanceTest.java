package healthdesk.e1;

import java.util.Arrays;

public class LookupPerformanceTest {
    public static void main(String[] args) {
        MemQueue queue = new MemQueue(100, 3);

        for (int i = 1; i <= 100; i++) {
            queue.registerPatient("P" + i, "Patient " + i, "General");
        }

        for (int i = 0; i < 1000; i++) {
            queue.getPatient("P" + ((i % 100) + 1));
        }

        long[] times = new long[1000];
        int successful = 0;
        int under10ms = 0;
        long total = 0;

        for (int i = 0; i < 1000; i++) {
            String id = "P" + ((i % 100) + 1);

            long start = System.nanoTime();
            var patient = queue.getPatient(id);
            long elapsed = System.nanoTime() - start;

            times[i] = elapsed;
            total += elapsed;

            if (patient != null) successful++;
            if (elapsed < 10_000_000) under10ms++;
        }

        Arrays.sort(times);

        double averageMs = total / 1_000_000.0 / 1000;
        double p95Ms = times[949] / 1_000_000.0;
        double percentage = under10ms / 10.0;

        System.out.println("===== LOOKUP PERFORMANCE =====");
        System.out.println("Total lookups: 1000");
        System.out.println("Successful lookups: " + successful);
        System.out.printf("Average latency: %.6f ms%n", averageMs);
        System.out.printf("95th percentile: %.6f ms%n", p95Ms);
        System.out.println("Under 10 ms: " + under10ms + "/1000");
        System.out.printf("Percentage under 10 ms: %.1f%%%n", percentage);

        if (successful == 1000 && percentage >= 95.0) {
            System.out.println("PASS: Lookup performance target met.");
        } else {
            System.out.println("FAIL: Lookup performance target not met.");
            System.exit(1);
        }
    }
}
