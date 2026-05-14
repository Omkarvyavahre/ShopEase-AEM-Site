package com.nbc.ubd.caf.core.listeners;

import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFResourceChangeListenerJobIdempotencyChecker;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.propertytypes.ServiceDescription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

@Component(
        service = ResourceChangeListener.class,
        immediate = true,
        property = {
                ResourceChangeListener.PATHS + "=" + CAFConstants.CAF_TAGS_ROOT,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_ADDED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_CHANGED
        }
)
@ServiceDescription("Listen on changes to CAF tags (idempotent with jobId)")
public class TagsChangedOnAuthorListener implements ResourceChangeListener {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    private static final Logger logger = LoggerFactory.getLogger(TagsChangedOnAuthorListener.class);

    @Override
    public void onChange(List<ResourceChange> changes) {
        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            return; // only on author
        }

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

            for (ResourceChange change : changes) {
                if (!change.getPath().startsWith(CAFConstants.CAF_TAGS_ROOT)) {
                    continue;
                }

                // start update tags in azure job
                String jobId = CAFResourceChangeListenerJobIdempotencyChecker.buildJobId(change, serviceResourceResolver);
                Map<String, Object> message = CAFResourceChangeListenerJobIdempotencyChecker.buildMessage(change, serviceResourceResolver);
                message.put(CAFConstants.JOB_PROPERTY_RUNMODE, "author");

                CAFResourceChangeListenerJobIdempotencyChecker.enqueueIdempotent(
                        jobManager,
                        CAFConstants.TOPIC_UPDATE_TAGS_IN_AZURE,
                        jobId,
                        message,
                        false
                );

                // start update assets as featured job
                jobId = CAFResourceChangeListenerJobIdempotencyChecker.buildJobId(change, serviceResourceResolver);
                message = CAFResourceChangeListenerJobIdempotencyChecker.buildMessage(change, serviceResourceResolver);
                message.put(CAFConstants.JOB_PROPERTY_CHANGEPATH, change.getPath());

                CAFResourceChangeListenerJobIdempotencyChecker.enqueueIdempotent(
                        jobManager,
                        CAFConstants.TOPIC_UPDATE_ASSETS_AS_FEATURED_FROM_TAGID,
                        jobId,
                        message,
                        false
                );
            }
        } catch (Exception e) {
            logger.error("Error processing tag change events", e);
        }
    }
}
