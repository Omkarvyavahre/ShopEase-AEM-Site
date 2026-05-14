package com.nbc.ubd.caf.core.listeners;

import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFReplicationEventGuard;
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
        immediate = true,
        property = {
                EventConstants.EVENT_TOPIC + "=" + DistributionEventTopics.AGENT_PACKAGE_DISTRIBUTED
        }
)
public class AuthorTagsReplicationListener implements EventHandler {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private static final Predicate<String> TAGS_PATHS =
            path -> path != null && path.startsWith("/content/cq:tags/caf-tags/");

    @Override
    public void handleEvent(Event event) {

        CAFReplicationEventGuard.EventDecision decision = CAFReplicationEventGuard.validate(
                event,
                runModesConfig,
                TAGS_PATHS
        );

        if (!decision.proceed) {
            logger.trace("Skipping tag distribution event: {}", decision.reason);
            return;
        }

        // We only need to trigger the job once per event if ANY tag path matches.
        logger.info("Detected tag publish via {}, sending message to {} job",
                event.getTopic(), CAFConstants.TOPIC_UPDATE_TAGS_IN_AZURE);

        Map<String, Object> message = new HashMap<>();
        message.put(CAFConstants.JOB_PROPERTY_RUNMODE, "publish");
        jobManager.addJob(CAFConstants.TOPIC_UPDATE_TAGS_IN_AZURE, message);
    }
}
