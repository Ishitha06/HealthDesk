
package healthdesk.e1;

import healthdesk.e1.hashmap.CustomHashMap;
import healthdesk.e1.lru.LRUCache;
import healthdesk.e1.model.PatientRecord;
import healthdesk.e1.model.QueueRecord;

import java.time.LocalDateTime;

/**
 * Central interface for E2 to access E1 MemQueue.
 *
 * Manages patient records, department queues and counter assignment.
 * E2 coordinates durable persistence through E3.
 */
public class MemQueue {

    private static final int DEFAULT_PATIENT_CAPACITY = 100;
    private static final int DEFAULT_COUNTER_COUNT = 3;

    private final LRUCache<String, PatientRecord> patientCache;
    private final CustomHashMap<String, QueueRecord> queueMap;
    private final CustomHashMap<String, Integer> counterIndexes;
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
        tokenToPatientId.put(token, patientId);

        return patient;
    }

    /**
     * Advances the serving token and updates the corresponding
     * patient status if that patient is still present in the LRU cache.
     *
     * E2 must coordinate updates for patients that have been evicted.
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
     * Restores a patient from E2's recovered or durable state.
     *
     * The normal LRU policy is preserved. If the cache is full,
     * its least recently used record will be evicted.
     */
    public void restorePatient(PatientRecord patient) {

        if (patient == null) {
            throw new IllegalArgumentException(
                    "Patient cannot be null"
            );
        }

        patientCache.put(patient.getPatientID(), patient);

        tokenToPatientId.put(
                patient.getToken(),
                patient.getPatientID()
        );
    }

    /**
     * Applies a patient record after E3 has durably committed it.
     *
     * If cacheIfMissing is false, an evicted patient is not
     * reinserted into the LRU cache.
     */
    public void applyCommittedPatient(
            PatientRecord patient,
            boolean cacheIfMissing) {

        if (patient == null) {
            throw new IllegalArgumentException(
                    "Patient cannot be null"
            );
        }

        PatientRecord cached = patientCache.get(
                patient.getPatientID()
        );

        if (cached != null || cacheIfMissing) {
            patientCache.put(
                    patient.getPatientID(),
                    patient
            );
        }

        tokenToPatientId.put(
                patient.getToken(),
                patient.getPatientID()
        );
    }

    /**
     * Removes a patient from the in-memory cache after E3
     * has durably committed the updated state.
     *
     * The token mapping is also removed, even if the patient
     * was previously evicted from the LRU cache.
     */
    public boolean deletePatient(String patientId, String token) {

        validateText(patientId, "Patient ID");
        validateText(token, "Patient token");

        patientCache.remove(patientId);
        tokenToPatientId.remove(token);

        return true;
    }

    /**
     * Restores a department queue from recovered state.
     */
    public void restoreQueue(QueueRecord queue) {

        if (queue == null) {
            throw new IllegalArgumentException(
                    "Queue cannot be null"
            );
        }

        queueMap.put(
                getQueueId(queue.getQueueId()),
                queue
        );
    }

    /**
     * Restores the next round-robin counter assignment index.
     *
     * The index is maintained separately for each department.
     */
    public void restoreCounterIndex(String department, int nextIndex) {

        validateText(department, "Department");

        if (nextIndex < 0) {
            throw new IllegalArgumentException(
                    "Counter index cannot be negative"
            );
        }

        counterIndexes.put(
                department.toUpperCase(),
                nextIndex
        );
    }

    /**
     * Returns the configured number of counters.
     */
    public int getCounterCount() {
        return counterCount;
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
