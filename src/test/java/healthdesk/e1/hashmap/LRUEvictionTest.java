
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;

public class LRUEvictionTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(2, 1);

        memQueue.registerPatient("P1001", "Patient One", "General");
        memQueue.registerPatient("P1002", "Patient Two", "General");

        if (memQueue.getPatientCacheSize() != 2) {
            throw new AssertionError("Cache should contain 2 patients");
        }

        memQueue.registerPatient("P1003", "Patient Three", "General");

        if (memQueue.getPatientCacheSize() != 2) {
            throw new AssertionError("Cache size should remain 2");
        }

        if (memQueue.getPatient("P1001") != null) {
            throw new AssertionError("Least recently used patient was not evicted");
        }

        if (memQueue.getPatient("P1002") == null) {
            throw new AssertionError("Patient P1002 should remain in cache");
        }

        if (memQueue.getPatient("P1003") == null) {
            throw new AssertionError("New patient should remain in cache");
        }

        System.out.println("E1-T14 LRU EVICTION TEST PASSED");
    }
}
