
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;

public class LRUCapacityTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(100, 1);

        for (int i = 1; i <= 100; i++) {
            memQueue.registerPatient(
                    "P" + i,
                    "Patient " + i,
                    "General"
            );
        }

        if (memQueue.getPatientCacheSize() != 100) {
            throw new AssertionError("Cache should contain exactly 100 patients");
        }

        if (memQueue.getPatient("P1") == null) {
            throw new AssertionError("P1 should exist before inserting patient 101");
        }

        // P1 was accessed, so P2 is now the least recently used entry.
        memQueue.registerPatient("P101", "Patient 101", "General");

        if (memQueue.getPatientCacheSize() != 100) {
            throw new AssertionError("Cache exceeded or fell below capacity");
        }

        if (memQueue.getPatient("P2") != null) {
            throw new AssertionError("P2 should have been evicted");
        }

        if (memQueue.getPatient("P1") == null) {
            throw new AssertionError("Recently accessed P1 should remain");
        }

        if (memQueue.getPatient("P101") == null) {
            throw new AssertionError("Patient 101 should exist");
        }

        System.out.println("E1-T15 LRU CAPACITY TEST PASSED");
    }
}
