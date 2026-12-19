
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;
import java.time.LocalDateTime;

public class CacheRestorationTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(2, 1);

        memQueue.registerPatient("P1201", "Patient One", "General");
        memQueue.registerPatient("P1202", "Patient Two", "General");
        memQueue.registerPatient("P1203", "Patient Three", "General");

        if (memQueue.getPatient("P1201") != null) {
            throw new AssertionError("P1201 should have been evicted");
        }

        PatientRecord recoveredPatient = new PatientRecord(
                "P1201",
                "Patient One",
                "GENERAL-1",
                "General",
                "WAITING",
                "Counter-1",
                LocalDateTime.now()
        );

        memQueue.restorePatient(recoveredPatient);

        PatientRecord restored = memQueue.getPatient("P1201");

        if (restored == null) {
            throw new AssertionError("Evicted patient was not restored");
        }

        if (!restored.getName().equals("Patient One")) {
            throw new AssertionError("Restored patient data is incorrect");
        }

        if (memQueue.getPatientCacheSize() != 2) {
            throw new AssertionError("Cache capacity was not maintained");
        }

        System.out.println("E1-T17 CACHE RESTORATION TEST PASSED");
    }
}
