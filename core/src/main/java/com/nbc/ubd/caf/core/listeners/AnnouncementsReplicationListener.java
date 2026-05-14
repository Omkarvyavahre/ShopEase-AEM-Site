package com.nbc.ubd.caf.core.listeners;

import com.nbc.ubd.caf.core.config.AnnouncementsListenerConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFReplicationEventGuard;
import org.apache.sling.distribution.event.DistributionEventProperties;
import org.apache.sling.distribution.event.DistributionEventTopics;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventConstants;
import org.osgi.service.event.EventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

@Component(
        service = EventHandler.class,
        immediate = true,
        property = {
                EventConstants.EVENT_TOPIC + "=" + DistributionEventTopics.AGENT_PACKAGE_DISTRIBUTED
        }
)
public class AnnouncementsReplicationListener implements EventHandler {

    private static final Predicate<String> ANNOUNCEMENTS_PATHS =
            path -> path.startsWith("/content/asset-share-commons/en/announcements/");

    /** Job payload key for distribution package id */
    private static final String PROP_PKG_ID = "caf:pkgId";

    @Reference private transient AnnouncementsListenerConfig announcementsListenerConfig;
    @Reference private transient RunModesConfig runModesConfig;
    @Reference private transient JobManager jobManager;

    private final Logger logger = LoggerFactory.getLogger(getClass());

    @Override
    public void handleEvent(Event event) {

        if (!announcementsListenerConfig.isSending_enabled()) {
            logger.info("CAF announcements sending is disabled via config");
            return;
        }

        CAFReplicationEventGuard.EventDecision decision = CAFReplicationEventGuard.validate(
                event, runModesConfig, ANNOUNCEMENTS_PATHS
        );

        if (!decision.proceed) {
            logger.debug("Skipping event: {}", decision.reason);
            return;
        }

        // include pkgId so the consumer can be idempotent per distribution
        final String pkgId = String.valueOf(event.getProperty(DistributionEventProperties.DISTRIBUTION_PACKAGE_ID));

        for (String path : decision.paths) {
            // optional safety: avoid concurrent duplicates
            if (CAFReplicationEventGuard.isJobAlreadyQueuedOrActive(jobManager, CAFConstants.TOPIC_SEND_ANNOUNCEMENTS, path)) {
                logger.debug("Job already queued/active for {}, skipping enqueue", path);
                continue;
            }

            Map<String, Object> payload = new HashMap<>();
            payload.put(CAFConstants.NODE_PATH, path);
            payload.put(PROP_PKG_ID, pkgId);

            // one-in-flight per path across the cluster
            String uniqueName = CAFReplicationEventGuard.uniqueJobName(CAFConstants.TOPIC_SEND_ANNOUNCEMENTS, path);
            CAFReplicationEventGuard.addClusterUniqueJob(jobManager, CAFConstants.TOPIC_SEND_ANNOUNCEMENTS, uniqueName, payload);

            logger.debug("Enqueued {} for {} (uniqueName={}, pkgId={})",
                    CAFConstants.TOPIC_SEND_ANNOUNCEMENTS, path, uniqueName, pkgId);
        }
    }
}
