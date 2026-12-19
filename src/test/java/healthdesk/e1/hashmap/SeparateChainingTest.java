
package healthdesk.e1.hashmap;

import java.util.ArrayList;
import java.util.List;

public class SeparateChainingTest {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }

        System.out.println("[PASS] " + message);
    }

    public static void main(String[] args) {

        int capacity = 10;

        CustomHashMap<String, String> map =
                new CustomHashMap<>(capacity, 0.9);

        List<String> keys = new ArrayList<>();
        int targetBucket = -1;

        for (int i = 0; keys.size() < 4; i++) {

            String key = "Patient" + i;
            int bucket = HashFunction.hash(key, capacity);

            if (targetBucket == -1) {
                targetBucket = bucket;
            }

            if (bucket == targetBucket) {
                keys.add(key);
            }
        }

        for (int i = 0; i < keys.size(); i++) {
            map.put(keys.get(i), "Record" + i);
        }

        check(map.size() == 4,
                "Four entries inserted into the same bucket");

        check(map.getMaxChainLength() == 4,
                "Collision bucket contains four linked entries");

        check(map.remove(keys.get(1)),
                "Middle entry removed successfully");

        check(map.get(keys.get(0)).equals("Record0"),
                "First entry remains accessible");

        check(map.get(keys.get(2)).equals("Record2"),
                "Third entry remains accessible");

        check(map.get(keys.get(3)).equals("Record3"),
                "Fourth entry remains accessible");

        check(map.get(keys.get(1)) == null,
                "Deleted entry is no longer accessible");

        check(map.getMaxChainLength() == 3,
                "Chain length updated after deletion");

        System.out.println("--------------------------------");
        System.out.println("E1-T07 SEPARATE CHAINING TEST PASSED");
    }
}
