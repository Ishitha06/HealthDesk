
package healthdesk.e1.hashmap;

public class CustomHashMap<K, V> {

    private EntryNode<K, V>[] buckets;
    private int capacity;
    private int size;

    private static final double DEFAULT_LOAD_FACTOR = 0.75;
    private final double loadFactorThreshold;

    private int collisionCount;
    private int maxChainLength;

    @SuppressWarnings("unchecked")
    public CustomHashMap(int capacity) {
        this(capacity, DEFAULT_LOAD_FACTOR);
    }

    @SuppressWarnings("unchecked")
    public CustomHashMap(int capacity, double loadFactorThreshold) {

        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity should be positive!");
        }

        if (loadFactorThreshold <= 0) {
            throw new IllegalArgumentException("Load factor threshold must be positive!");
        }

        this.capacity = capacity;
        this.loadFactorThreshold = loadFactorThreshold;
        this.buckets = (EntryNode<K, V>[]) new EntryNode[capacity];

        this.size = 0;
        this.collisionCount = 0;
        this.maxChainLength = 0;
    }

    public void put(K key, V value) {

        if (key == null) {
            throw new IllegalArgumentException("Key cannot be null!");
        }

        int index = getIndex(key);

        EntryNode<K, V> current = buckets[index];
        EntryNode<K, V> previous = null;

        // Check whether key already exists
        while (current != null) {

            if (current.getkey().equals(key)) {
                current.setValue(value);
                return;
            }

            previous = current;
            current = current.getNext();
        }

        // Insert new entry using separate chaining
        EntryNode<K, V> newNode = new EntryNode<>(key, value);

        if (previous == null) {
            buckets[index] = newNode;
        } else {
            previous.setNext(newNode);
            collisionCount++;
        }

        size++;

        updateMaxChainLength();

        // Resize when load factor exceeds threshold
        if (getLoadFactor() > loadFactorThreshold) {
            resize();
        }
    }

    public V get(K key) {

        if (key == null) {
            throw new IllegalArgumentException("Key cannot be null!");
        }

        int index = getIndex(key);

        EntryNode<K, V> current = buckets[index];

        while (current != null) {

            if (current.getkey().equals(key)) {
                return current.getValue();
            }

            current = current.getNext();
        }

        return null;
    }

    public boolean containsKey(K key) {

        if (key == null) {
            throw new IllegalArgumentException("Key cannot be null!");
        }

        int index = getIndex(key);
        EntryNode<K, V> current = buckets[index];

        while (current != null) {

            if (current.getkey().equals(key)) {
                return true;
            }

            current = current.getNext();
        }

        return false;
    }

    public boolean remove(K key) {

        if (key == null) {
            throw new IllegalArgumentException("Key cannot be null!");
        }

        int index = getIndex(key);

        EntryNode<K, V> current = buckets[index];
        EntryNode<K, V> previous = null;

        while (current != null) {

            if (current.getkey().equals(key)) {

                if (previous == null) {
                    buckets[index] = current.getNext();
                } else {
                    previous.setNext(current.getNext());
                }

                size--;

                // Recalculate collision statistics
                recalculateStatistics();

                return true;
            }

            previous = current;
            current = current.getNext();
        }

        return false;
    }

    @SuppressWarnings("unchecked")
    private void resize() {

        int oldCapacity = capacity;

        if (oldCapacity > Integer.MAX_VALUE / 2) {
            throw new IllegalStateException("HashMap capacity limit reached!");
        }

        EntryNode<K, V>[] oldBuckets = buckets;

        capacity = oldCapacity * 2;
        buckets = (EntryNode<K, V>[]) new EntryNode[capacity];

        // Reset collision statistics
        collisionCount = 0;
        maxChainLength = 0;

        // Rehash all existing entries
        for (EntryNode<K, V> head : oldBuckets) {

            EntryNode<K, V> current = head;

            while (current != null) {

                EntryNode<K, V> next = current.getNext();

                int newIndex = getIndex(current.getkey());

                EntryNode<K, V> existing = buckets[newIndex];

                if (existing == null) {
                    buckets[newIndex] = current;
                } else {
                    EntryNode<K, V> last = existing;

                    while (last.getNext() != null) {
                        last = last.getNext();
                    }

                    last.setNext(current);
                    collisionCount++;
                }

                current.setNext(null);

                updateMaxChainLength();

                current = next;
            }
        }

        System.out.println(
                "HashMap resized: " + oldCapacity + " -> " + capacity
        );
    }

    private int getIndex(K key) {
        return Math.floorMod(
                HashFunction.hash(key.toString(), capacity),
                capacity
        );
    }

    private void updateMaxChainLength() {

        int currentMax = 0;

        for (EntryNode<K, V> head : buckets) {

            int chainLength = 0;
            EntryNode<K, V> current = head;

            while (current != null) {
                chainLength++;
                current = current.getNext();
            }

            currentMax = Math.max(currentMax, chainLength);
        }

        maxChainLength = currentMax;
    }

    private void recalculateStatistics() {

        collisionCount = 0;
        maxChainLength = 0;

        for (EntryNode<K, V> head : buckets) {

            int chainLength = 0;
            EntryNode<K, V> current = head;

            while (current != null) {
                chainLength++;
                current = current.getNext();
            }

            if (chainLength > 1) {
                collisionCount += chainLength - 1;
            }

            maxChainLength = Math.max(maxChainLength, chainLength);
        }
    }

    public int size() {
        return size;
    }

    public int getCapacity() {
        return capacity;
    }

    public double getLoadFactor() {
        return (double) size / capacity;
    }

    public double getLoadFactorThreshold() {
        return loadFactorThreshold;
    }

    public int getCollisionCount() {
        return collisionCount;
    }

    public int getMaxChainLength() {
        return maxChainLength;
    }

    public boolean isEmpty() {
        return size == 0;
    }
}
