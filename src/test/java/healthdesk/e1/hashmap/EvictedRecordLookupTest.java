
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

public class EvictedRecordLookupTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(2, 1);

        memQueue.registerPatient("P1101", "Patient One", "General");
        memQueue.registerPatient("P1102", "Patient Two", "General");
        memQueue.registerPatient("P1103", "Patient Three", "General");

        PatientRecord evictedPatient = memQueue.getPatient("P1101");

        if (evictedPatient != null) {
            throw new AssertionError("Evicted patient should not be found in cache");
        }

        if (memQueue.getPatientCacheSize() != 2) {
            throw new AssertionError("Cache should still contain 2 patients");
        }

        if (memQueue.getPatient("P1102") == null) {
            throw new AssertionError("P1102 should still be in cache");
        }

        if (memQueue.getPatient("P1103") == null) {
            throw new AssertionError("P1103 should still be in cache");
        }

        System.out.println("E1-T16 EVICTED RECORD LOOKUP TEST PASSED");
    }
}
