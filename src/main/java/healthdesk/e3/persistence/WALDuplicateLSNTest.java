
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class WALDuplicateLSNTest {

    public static void main(String[] args) throws Exception {

        Path directory = Path.of("data", "wal-duplicate-lsn-tests");
        Files.createDirectories(directory);

        Path walPath = directory.resolve("duplicate.log");

        Files.writeString(
                walPath,
                "1|PUT|UEFUSUVOVC1QMTAx|QWJoaW5hdg==\n"
                        + "1|PUT|UEFUSUVOVC1QMTAy|UHJpeWE=\n"
        );

        WALManager manager =
                new WALManager(new LSNManager(), walPath);

        List<WALRecord> records = manager.readAllRecords();

        if (records.size() != 2
                || records.get(0).getLsn() != 1
                || records.get(1).getLsn() != 1) {

            throw new AssertionError(
                    "Unexpected duplicate LSN test result."
            );
        }

        System.out.println("Records read: " + records.size());
        System.out.println(
                "First LSN: " + records.get(0).getLsn()
        );
        System.out.println(
                "Second LSN: " + records.get(1).getLsn()
        );

        System.out.println(
                "OBSERVED: Duplicate LSN records accepted by WAL reader."
        );

        System.out.println("DUPLICATE LSN TEST COMPLETED");
    }
}
