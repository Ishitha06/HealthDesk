
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

public class LRUAccessTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(2, 1);

        memQueue.registerPatient("P901", "Patient One", "General");
        memQueue.registerPatient("P902", "Patient Two", "General");

        // Access P901 to make it the most recently used entry.
        PatientRecord accessed = memQueue.getPatient("P901");

        if (accessed == null) {
            throw new AssertionError("Patient P901 should exist");
        }

        // Adding P903 should evict P902, not P901.
        memQueue.registerPatient("P903", "Patient Three", "General");

        if (memQueue.getPatient("P901") == null) {
            throw new AssertionError("Recently accessed patient was evicted");
        }

        if (memQueue.getPatient("P902") != null) {
            throw new AssertionError("Least recently used patient was not evicted");
        }

        if (memQueue.getPatient("P903") == null) {
            throw new AssertionError("New patient should exist in cache");
        }

        System.out.println("E1-T13 LRU ACCESS UPDATE TEST PASSED");
    }
}
