package healthdesk.e1.hashmap;

public class HashMapResizeTest {

    public static void main(String[] args) {

        CustomHashMap<String, Integer> map =
                new CustomHashMap<>(4);

        for (int i = 1; i <= 10; i++) {

            map.put("P" + i, i);

            System.out.println(
                    "Inserted: P" + i
                            + " | Size: " + map.size()
                            + " | Capacity: " + map.getCapacity()
                            + " | Load Factor: " + map.getLoadFactor()
            );
        }

        System.out.println("\nChecking stored records:");

        for (int i = 1; i <= 10; i++) {
            System.out.println("P" + i + " = " + map.get("P" + i));
        }
    }
}