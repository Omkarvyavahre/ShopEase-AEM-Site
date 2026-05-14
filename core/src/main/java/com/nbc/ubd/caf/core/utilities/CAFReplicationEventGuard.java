package com.nbc.ubd.caf.core.utilities;

import com.day.cq.replication.ReplicationAction;
import com.day.cq.replication.ReplicationActionType;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.resource.*;
import org.apache.sling.distribution.event.DistributionEventProperties;
import org.apache.sling.distribution.event.DistributionEventTopics;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.event.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Centralized validator, de-dupe, and job utilities for AEM replication and distribution events.
 *
 * Cluster-wide uniqueness:
 *  - Set the standard job-name property on the payload (key "job.name") and call addJob(topic, props).
 *    Sling treats jobs with the same name as cluster-unique (processed once across the cluster).
 */
public final class CAFReplicationEventGuard {

    private CAFReplicationEventGuard() {}

    private static final Logger LOG = LoggerFactory.getLogger(CAFReplicationEventGuard.class);

    /** Sling job property key for the cluster-unique job name. */
    private static final String PROPERTY_JOB_NAME = "job.name";

    /** TTL for suppressing duplicate distribution events with the same package id and path on a single pod. */
    private static final long DEDUPE_TTL_MS = TimeUnit.MINUTES.toMillis(10);

    private static final String CLAIM_ROOT = "/var/caf/event-claims";
    private static final String PROP_TS = "caf:ts";

    /**
     * In-memory cache of seen distribution keys "pkgId|path" with last-seen timestamp.
     * Works on a single author pod. For multiple pods, also use cluster-unique job names (helpers below).
     */
    private static final ConcurrentHashMap<String, Long> SEEN_DISTRIBUTION_KEYS = new ConcurrentHashMap<>();

    /** Unified decision/result object your listeners can consume. */
    public static final class EventDecision {
        public final boolean proceed;
        public final String reason;         // why not, if proceed=false
        public final String[] paths;        // normalized and filtered paths
        public final boolean activateLike;  // ACTIVATE (replication) or ADD (distribution)

        private EventDecision(boolean proceed, String reason, String[] paths, boolean activateLike) {
            this.proceed = proceed;
            this.reason = reason;
            this.paths = paths;
            this.activateLike = activateLike;
        }

        public static EventDecision block(String reason) {
            return new EventDecision(false, reason, new String[0], false);
        }

        public static EventDecision allow(String[] paths, boolean activateLike) {
            return new EventDecision(true, null, paths != null ? paths : new String[0], activateLike);
        }
    }

    /**
     * High-level validator used by listeners.
     *
     * Steps:
     *  1) Only run on author
     *  2) Skip external events
     *  3) Normalize topic to {activateLike, paths}
     *  4) Apply path filter (predicate)
     *  5) For distribution, suppress duplicate {packageId + path} within TTL and only return first-seen paths
     */
    public static EventDecision validate(
            Event event,
            RunModesConfig runModesConfig,
            Predicate<String> pathPredicate
    ) {

        if (runModesConfig == null) {
            return EventDecision.block("missing runModesConfig");
        }

        // 1) author only
        if (!runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            return EventDecision.block("not in author runmode");
        }

        // 2) external?
        if (isExternalAEMProcess(event)) {
            return EventDecision.block("external event");
        }

        // 3) normalize topic
        final String topic = event.getTopic();
        boolean activateLike = false;
        String[] paths = new String[0];
        boolean isDistribution = false;
        String distributionPackageId = null;

        if (Objects.equals(topic, ReplicationAction.EVENT_TOPIC)) {
            ReplicationAction action = null;
            try {
                action = ReplicationAction.fromEvent(event);
            } catch (Exception ignored) {
                // fall through
            }
            if (action == null) {
                return EventDecision.block("replication action parse failed");
            }
            activateLike = (ReplicationActionType.ACTIVATE == action.getType());
            String path = action.getPath();
            if (path != null) {
                paths = new String[]{path};
            }

        } else if (Objects.equals(topic, DistributionEventTopics.AGENT_PACKAGE_DISTRIBUTED)) {
            isDistribution = true;

            Object distType = event.getProperty(DistributionEventProperties.DISTRIBUTION_TYPE);
            activateLike = (distType != null && "ADD".equalsIgnoreCase(distType.toString()));

            Object p = event.getProperty(DistributionEventProperties.DISTRIBUTION_PATHS);
            paths = toPathArray(p);

            // Try constant first, then fallbacks seen in the wild
            distributionPackageId = getStringProp(event,
                    DistributionEventProperties.DISTRIBUTION_PACKAGE_ID,
                    "distribution.package.id", "pkgId", "package.id"
            );

            LOG.trace("Guard: topic={}, distType={}, pkgId={}, paths={}",
                    topic, distType, distributionPackageId, Arrays.toString(paths));

        } else {
            return EventDecision.block("unexpected topic: " + topic);
        }

        if (!activateLike) {
            return EventDecision.block("not activate-like");
        }
        if (paths.length == 0) {
            return EventDecision.block("no paths");
        }

        // 4) path predicate
        String[] filtered = Arrays.stream(paths)
                .filter(Objects::nonNull)
                .filter(pathPredicate != null ? pathPredicate : s -> true)
                .toArray(String[]::new);

        if (filtered.length == 0) {
            return EventDecision.block("no paths matched predicate");
        }

        // 5) de-dupe for distribution events using pkgId + path and return only first-seen paths (single-pod)
        if (isDistribution) {
            if (distributionPackageId == null || distributionPackageId.isEmpty()) {
                LOG.trace("Guard: distribution event without package id, allowing all filtered paths");
                return EventDecision.allow(filtered, true);
            }

            long now = System.currentTimeMillis();
            // opportunistic cleanup
            SEEN_DISTRIBUTION_KEYS.entrySet().removeIf(e -> (now - e.getValue()) > DEDUPE_TTL_MS);

            List<String> firstSeen = new ArrayList<>(filtered.length);
            for (String path : filtered) {
                final String key = distributionPackageId + "|" + path;
                Long prev = SEEN_DISTRIBUTION_KEYS.putIfAbsent(key, now);
                if (prev == null) {
                    LOG.trace("Guard: first-seen distribution key={}", key);
                    firstSeen.add(path);
                } else if ((now - prev) > DEDUPE_TTL_MS) {
                    // expired entry, refresh and treat as new
                    SEEN_DISTRIBUTION_KEYS.put(key, now);
                    LOG.debug("Guard: expired key refreshed, treating as first-seen key={}", key);
                    firstSeen.add(path);
                } else {
                    LOG.trace("Guard: duplicate distribution within TTL key={}", key);
                }
            }

            if (firstSeen.isEmpty()) {
                return EventDecision.block("duplicate distribution within TTL");
            }

            filtered = firstSeen.toArray(new String[0]);
        }

        return EventDecision.allow(filtered, true);
    }

    /** Heuristic used by multiple listeners to skip cross-node writes. */
    public static boolean isExternalAEMProcess(Event event) {
        Object v1 = event.getProperty("event.external");
        if (v1 instanceof Boolean && (Boolean) v1) return true;

        Object v2 = event.getProperty("external");
        if (v2 instanceof Boolean && (Boolean) v2) return true;

        Object userId = event.getProperty("userID");
        return userId != null && "oak:unknown".equals(userId.toString());
    }

    /** Testing and admin helper. Clears the single-pod de-dupe cache. */
    public static void resetDistributionDedupeCache() {
        SEEN_DISTRIBUTION_KEYS.clear();
    }

    // ---------- Cluster-wide job utilities (no JobUtil, no 3-arg overload) ----------

    /** Generate a stable, cluster-unique job name. */
    public static String uniqueJobName(final String topic, final String... parts) {
        final String base = String.join("|", parts);
        return topic + ":" + base;
    }

    /**
     * Add a cluster-unique job by setting "job.name" and using the 2-arg addJob.
     * Works across the cluster even when the 3-arg overload is not available.
     */
    public static Job addClusterUniqueJob(final JobManager jobManager,
                                          final String topic,
                                          final String uniqueName,
                                          final Map<String, Object> props) {
        if (jobManager == null || topic == null || uniqueName == null || props == null) {
            return null;
        }
        props.put(PROPERTY_JOB_NAME, uniqueName); // mark as cluster-unique
        return jobManager.addJob(topic, props);
    }

    /**
     * Utility: quickly check whether there is already a QUEUED or ACTIVE job for the same topic and path.
     * This is belt-and-suspenders on top of event de-dupe and cluster-unique names.
     */
    public static boolean isJobAlreadyQueuedOrActive(
            final JobManager jobManager,
            final String topic,
            final String pathPropertyName,
            final String pathValue
    ) {
        if (jobManager == null || topic == null || pathPropertyName == null || pathValue == null) {
            return false;
        }
        try {
            Iterable<Job> jobs = jobManager.findJobs(JobManager.QueryType.ALL, topic, -1, (Map<String, Object>[]) null);
            if (jobs == null) return false;

            for (Job job : jobs) {
                Object p = job.getProperty(pathPropertyName);
                if (pathValue.equals(p)) {
                    Job.JobState s = job.getJobState();
                    if (s == Job.JobState.QUEUED || s == Job.JobState.ACTIVE) {
                        if (LOG.isDebugEnabled()) {
                            LOG.trace("Guard: found existing job for topic={} pathPropertyName={} pathValue={} state={}",
                                    topic, pathPropertyName, pathValue, s);
                        }
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Guard: error while scanning jobs for topic={} pathPropertyName={} pathValue={}. Proceeding.",
                    topic, pathPropertyName, pathValue, e);
        }
        return false;
    }

    /** Convenience overload that assumes the path is stored in CAFConstants.NODE_PATH. */
    public static boolean isJobAlreadyQueuedOrActive(
            final JobManager jobManager,
            final String topic,
            final String pathValue
    ) {
        return isJobAlreadyQueuedOrActive(jobManager, topic, CAFConstants.NODE_PATH, pathValue);
    }

    // ---------- Internals ----------

    // util: get first non-empty string for any of the keys
    private static String getStringProp(final Event e, final String... keys) {
        for (String k : keys) {
            Object v = e.getProperty(k);
            if (v != null) {
                String s = v.toString();
                if (!s.isEmpty()) {
                    return s;
                }
            }
        }
        return null;
    }

    // util: normalize distribution paths
    @SuppressWarnings("unchecked")
    private static String[] toPathArray(final Object pathsObj) {
        if (pathsObj instanceof String[]) {
            return (String[]) pathsObj;
        }
        if (pathsObj instanceof Collection) {
            return ((Collection<Object>) pathsObj).stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toArray(String[]::new);
        }
        if (pathsObj instanceof String) {
            return new String[]{(String) pathsObj};
        }
        return new String[0];
    }

    /** SHA-1 hex for stable, filesystem-safe keys */
    private static String sha1Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /**
     * Cluster-wide once-only claim for an event key (e.g., pkgId|path).
     * Returns true iff this node successfully claimed within TTL. If a recent claim exists, returns false.
     *
     * Requires a service user mapped to your bundle (e.g., "caf-writer") with write access to /var/caf.
     */
    public static boolean claimEventOnce(ResourceResolverFactory rrf, String serviceSubservice,
                                         String eventKey, long ttlMs) {
        Map<String, Object> auth = Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, serviceSubservice);
        try (ResourceResolver rr = rrf.getServiceResourceResolver(auth)) {
            final long now = System.currentTimeMillis();
            final String hex = sha1Hex(eventKey);
            final String parentPath = CLAIM_ROOT + "/" + hex.substring(0, 2); // shard a bit
            final String leafName = hex.substring(2);
            // Ensure parent exists
            Resource parent = ResourceUtil.getOrCreateResource(rr, parentPath, "sling:Folder", "sling:Folder", true);
            Resource claim = parent.getChild(leafName);

            if (claim != null) {
                ValueMap vm = claim.getValueMap();
                long ts = vm.get(PROP_TS, 0L);
                if (now - ts < ttlMs) {
                    // recent claim → someone already processed this event cluster-wide
                    return false;
                }
                // refresh timestamp to extend claim window
                ModifiableValueMap mvm = claim.adaptTo(ModifiableValueMap.class);
                mvm.put(PROP_TS, now);
                rr.commit();
                return true;
            }

            // Try to create claim atomically
            Map<String, Object> props = new HashMap<>();
            props.put("jcr:primaryType", "nt:unstructured");
            props.put(PROP_TS, now);
            rr.create(parent, leafName, props);
            rr.commit();
            return true;

        } catch (org.apache.sling.api.resource.PersistenceException e) {
            // If another node created the claim between our read and create -> treat as not claimed by us
            return false;
        } catch (LoginException e) {
            LOG.warn("Guard: cannot open service resolver for event claim; proceeding without claim", e);
            return true; // fail-open to avoid blocking real work
        }
    }
}
