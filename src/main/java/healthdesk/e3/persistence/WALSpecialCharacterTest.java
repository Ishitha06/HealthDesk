
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class WALSpecialCharacterTest {

    public static void main(String[] args) throws Exception {

        Path testPath = Path.of("data", "wal-special-character-test.log");
        Files.createDirectories(testPath.getParent());
        Files.deleteIfExists(testPath);

        LSNManager lsnManager = new LSNManager();
        WALManager walManager = new WALManager(lsnManager, testPath);

        String specialKey = "PATIENT-தமிழ்-患者-101";
        String specialValue = "Name: Ishitha | Department: Heart & Care\n"
                + "Notes: comma, equals=, symbols !@#$%^&*()";

        walManager.append(
                WALRecord.Operation.PUT,
                specialKey,
                specialValue
        );

        List<WALRecord> records = walManager.readAllRecords();

        if (records.size() != 1) {
            throw new AssertionError("Expected exactly one WAL record.");
        }

        WALRecord recovered = records.get(0);

        if (!specialKey.equals(recovered.getKey())) {
            throw new AssertionError("Special-character key mismatch.");
        }

        if (!specialValue.equals(recovered.getValue())) {
            throw new AssertionError("Special-character value mismatch.");
        }

        System.out.println("Special-character key: PASSED");
        System.out.println("Special-character value: PASSED");
        System.out.println("Unicode and newline round-trip: PASSED");
        System.out.println("E3-T05 WAL DATA ENCODING TEST PASSED");
    }
}
