package com.nbc.ubd.caf.core.utilities;

import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.JobManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Utility to create idempotent Sling Jobs across AEMaaCS author/publish pods.
 * Provides helpers to build consistent jobId and message payloads.
 */
public class CAFResourceChangeListenerJobIdempotencyChecker {

    private static final Logger logger = LoggerFactory.getLogger(CAFResourceChangeListenerJobIdempotencyChecker.class);

    private CAFResourceChangeListenerJobIdempotencyChecker() {
        // static utility
    }

    /**
     * Build a job payload and id based on a ResourceChange (includes lastModified if present).
     */
    public static Map<String, Object> buildMessage(ResourceChange change, ResourceResolver resolver) {
        Map<String, Object> message = new HashMap<>();
        message.put("changePath", change.getPath());
        message.put("changeType", change.getType().name());

        String lastModified = null;
        if (resolver != null) {
            Resource res = resolver.getResource(change.getPath());
            if (res != null) {
                ValueMap vm = res.adaptTo(ValueMap.class);
                if (vm != null && vm.containsKey("jcr:lastModified")) {
                    lastModified = String.valueOf(vm.get("jcr:lastModified"));
                }
            }
        }

        if (lastModified != null) {
            message.put("lastModified", lastModified);
        }

        return message;
    }

    /**
     * Compute a stable jobId from a ResourceChange (path + type + optional lastModified).
     */
    public static String buildJobId(ResourceChange change, ResourceResolver resolver) {
        String lastModified = null;
        if (resolver != null) {
            Resource res = resolver.getResource(change.getPath());
            if (res != null) {
                ValueMap vm = res.adaptTo(ValueMap.class);
                if (vm != null && vm.containsKey("jcr:lastModified")) {
                    lastModified = String.valueOf(vm.get("jcr:lastModified"));
                }
            }
        }

        return lastModified != null
                ? change.getPath() + ":" + change.getType().name() + ":" + lastModified
                : change.getPath() + ":" + change.getType().name();
    }

    /**
     * Enqueue a Sling job idempotently.
     */
    public static Job enqueueIdempotent(JobManager jobManager,
                                        String topic,
                                        String jobId,
                                        Map<String, Object> properties,
                                        boolean allowReplay) {

        if (!allowReplay) {
            boolean exists = jobManager.findJobs(JobManager.QueryType.ALL, topic, 0, null)
                    .stream()
                    .anyMatch(j -> jobId.equals(j.getProperty("jobId", String.class)));

            if (exists) {
                logger.debug("Skipping duplicate job for topic={} jobId={}", topic, jobId);
                return null;
            }
        }

        properties.put("jobId", jobId);
        Job job = jobManager.createJob(topic)
                .properties(properties)
                .add();

        if (job != null) {
            logger.info("Enqueued job topic={} jobId={}", topic, jobId);
        } else {
            logger.warn("Failed to enqueue job topic={} jobId={}", topic, jobId);
        }

        return job;
    }
}