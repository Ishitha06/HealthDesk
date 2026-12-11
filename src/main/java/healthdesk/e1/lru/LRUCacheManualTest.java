
package healthdesk.e1.lru;

public class LRUCacheManualTest {

        public static void main(String[] args) {

                LRUCache<String, Integer> cache = new LRUCache<>(3);

                System.out.println("===== LRU CACHE TEST =====");

                cache.put("P101", 101);
                cache.put("P102", 102);
                cache.put("P103", 103);

                System.out.println("Initial size: " + cache.size());

                // Access P101 to make it most recently used
                cache.get("P101");

                // Insert P104; P102 should be evicted
                cache.put("P104", 104);

                System.out.println("\nAfter inserting P104:");

                System.out.println("P101: " + cache.get("P101"));
                System.out.println("P102: " + cache.get("P102"));
                System.out.println("P103: " + cache.get("P103"));
                System.out.println("P104: " + cache.get("P104"));

                System.out.println("\nCache size: " + cache.size());

                System.out.println("\n===== CAPACITY 100 TEST =====");

                LRUCache<Integer, Integer> largeCache = new LRUCache<>(100);

                for (int i = 1; i <= 101; i++) {
                        largeCache.put(i, i);
                }

                System.out.println("Capacity: 100");
                System.out.println("Final size: " + largeCache.size());
                System.out.println("Record 1: " + largeCache.get(1));
                System.out.println("Record 2: " + largeCache.get(2));
                System.out.println("Record 101: " + largeCache.get(101));
        }
}
