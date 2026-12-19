
package healthdesk.e1.hashmap;

import java.util.ArrayList;
import java.util.List;

public class HashCollisionTest {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }

        System.out.println("[PASS] " + message);
    }

    public static void main(String[] args) {

        int capacity = 10;
        int requiredCollisions = 3;

        CustomHashMap<String, String> map =
                new CustomHashMap<>(capacity, 0.9);

        List<String> keys = new ArrayList<>();
        int targetBucket = -1;

        for (int i = 0; keys.size() < requiredCollisions; i++) {

            String key = "Patient" + i;
            int bucket = HashFunction.hash(key, capacity);

            if (targetBucket == -1) {
                targetBucket = bucket;
            }

            if (bucket == targetBucket) {
                keys.add(key);
            }
        }

        System.out.println("Testing bucket: " + targetBucket);

        for (int i = 0; i < keys.size(); i++) {
            map.put(keys.get(i), "Record" + (i + 1));
        }

        check(map.size() == 3,
                "All three colliding keys are inserted");

        check(map.getCollisionCount() == 2,
                "Collision count is correctly maintained");

        check(map.getMaxChainLength() == 3,
                "Maximum chain length is three");

        for (int i = 0; i < keys.size(); i++) {
            check(
                    ("Record" + (i + 1)).equals(map.get(keys.get(i))),
                    "Correct value retrieved for " + keys.get(i)
            );
        }

        System.out.println("--------------------------------");
        System.out.println("E1-T06 HASH COLLISION TEST PASSED");
    }
}
