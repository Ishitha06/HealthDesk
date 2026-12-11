
package healthdesk.e1;

import healthdesk.e1.hashmap.CustomHashMap;
import healthdesk.e1.lru.LRUCache;
import healthdesk.e1.model.PatientRecord;
import healthdesk.e1.model.QueueRecord;

import java.time.LocalDateTime;

/**
 * Central interface for E2 to access E1 MemQueue.
 * Manages patient records, department queues and counter assignment.
 */
public class MemQueue {

    private static final int DEFAULT_PATIENT_CAPACITY = 100;
    private static final int DEFAULT_COUNTER_COUNT = 3;

    private final LRUCache<String, PatientRecord> patientCache;
    private final CustomHashMap<String, QueueRecord> queueMap;
    private final CustomHashMap<String, Integer> counterIndexes;

    // Temporary token-to-patient lookup.
    // E3 integration will handle patients evicted from the LRU cache.
    private final CustomHashMap<String, String> tokenToPatientId;

    private final int counterCount;

    public MemQueue() {
        this(DEFAULT_PATIENT_CAPACITY, DEFAULT_COUNTER_COUNT);
    }

    public MemQueue(int patientCapacity, int counterCount) {

        if (patientCapacity <= 0 || counterCount <= 0) {
            throw new IllegalArgumentException(
                    "Patient capacity and counter count must be positive"
            );
        }

        this.patientCache = new LRUCache<>(patientCapacity);
        this.queueMap = new CustomHashMap<>(16);
        this.counterIndexes = new CustomHashMap<>(16);
        this.tokenToPatientId = new CustomHashMap<>(16);

        this.counterCount = counterCount;
    }

    /**
     * Registers a patient and generates a department-specific token.
     */
    public PatientRecord registerPatient(
            String patientId,
            String name,
            String department) {

        validateText(patientId, "Patient ID");
        validateText(name, "Patient name");
        validateText(department, "Department");

        if (patientCache.get(patientId) != null) {
            throw new IllegalStateException(
                    "Patient already exists: " + patientId
            );
        }

        QueueRecord queue = getOrCreateQueue(department);

        int nextToken = queue.getLastIssuedToken() + 1;

        String token = department.toUpperCase()
                .replaceAll("\\s+", "") + "-" + nextToken;

        String assignedCounter = assignCounter(department);

        PatientRecord patient = new PatientRecord(
                patientId,
                name,
                token,
                department,
                "WAITING",
                assignedCounter,
                LocalDateTime.now()
        );

        queue.setLastIssuedToken(nextToken);
        queue.setWaitingCount(queue.getWaitingCount() + 1);

        patientCache.put(patientId, patient);

        // Maintain token-to-patient mapping for NEXT_TOKEN.
        tokenToPatientId.put(token, patientId);

        return patient;
    }

    /**
     * Advances the serving token and updates the corresponding
     * patient status if that patient is still present in the LRU cache.
     */
    public QueueRecord advanceServingToken(String department) {

        validateText(department, "Department");

        QueueRecord queue = getOrCreateQueue(department);

        if (queue.getServingToken() >= queue.getLastIssuedToken()) {
            throw new IllegalStateException(
                    "No waiting patient in " + department
            );
        }

        int nextServingToken = queue.getServingToken() + 1;

        String token = department.toUpperCase()
                .replaceAll("\\s+", "") + "-" + nextServingToken;

        String patientId = tokenToPatientId.get(token);

        if (patientId != null) {

            PatientRecord patient = patientCache.get(patientId);

            if (patient != null) {
                patient.setStatus("IN_SERVICE");
                patientCache.put(patientId, patient);
            }
        }

        queue.setServingToken(nextServingToken);
        queue.setWaitingCount(queue.getWaitingCount() - 1);

        return queue;
    }

    /**
     * Retrieves a patient from the LRU cache.
     */
    public PatientRecord getPatient(String patientId) {

        validateText(patientId, "Patient ID");

        return patientCache.get(patientId);
    }

    /**
     * Retrieves a department queue.
     */
    public QueueRecord getQueue(String queueId) {

        validateText(queueId, "Queue ID");

        return queueMap.get(getQueueId(queueId));
    }

    /**
     * Updates a patient's supported fields.
     */
    public void updatePatient(
            String patientId,
            String field,
            String newValue) {

        validateText(patientId, "Patient ID");
        validateText(field, "Field");
        validateText(newValue, "New value");

        PatientRecord patient = patientCache.get(patientId);

        if (patient == null) {
            throw new IllegalStateException(
                    "Patient not found in cache: " + patientId
            );
        }

        switch (field.toUpperCase()) {

            case "NAME":
                patient.setName(newValue);
                break;

            case "STATUS":
                patient.setStatus(newValue);
                break;

            case "COUNTER":
            case "ASSIGNEDCOUNTER":
                patient.setAssignedCounter(newValue);
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported patient field: " + field
                );
        }

        patientCache.put(patientId, patient);
    }

    /**
     * Returns the current number of cached patients.
     */
    public int getPatientCacheSize() {
        return patientCache.size();
    }

    /**
     * Gets an existing department queue or creates one.
     */
    private QueueRecord getOrCreateQueue(String department) {

        String queueId = getQueueId(department);

        QueueRecord queue = queueMap.get(queueId);

        if (queue == null) {

            queue = new QueueRecord(
                    queueId,
                    department,
                    0,
                    0,
                    0,
                    counterCount
            );

            queueMap.put(queueId, queue);
        }

        return queue;
    }

    /**
     * Assigns counters using round-robin scheduling.
     */
    private String assignCounter(String department) {

        String key = department.toUpperCase();

        Integer currentIndex = counterIndexes.get(key);

        if (currentIndex == null) {
            currentIndex = 0;
        }

        int assignedIndex = currentIndex % counterCount;

        counterIndexes.put(key, assignedIndex + 1);

        return "COUNTER-" + (assignedIndex + 1);
    }

    private String getQueueId(String department) {
        return department.toUpperCase();
    }

    /**
     * Validates required text fields.
     */
    private void validateText(String value, String fieldName) {

        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    fieldName + " cannot be empty"
            );
        }
    }
}
