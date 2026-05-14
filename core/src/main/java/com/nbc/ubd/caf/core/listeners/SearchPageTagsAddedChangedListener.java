package com.nbc.ubd.caf.core.listeners;

import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.propertytypes.ServiceDescription;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component(service = ResourceChangeListener.class,
        immediate = true,
        property = {
                ResourceChangeListener.PATHS + "=" + CAFConstants.CONTENT_ROOT,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_ADDED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_CHANGED
        }
)
@ServiceDescription("listen on updates to CAF content, filter for search.html pages")
public class SearchPageTagsAddedChangedListener implements ResourceChangeListener {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    @Override
    public void onChange(List<ResourceChange> changes) {

        if (null != changes) {
            if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

                changes.forEach(change -> {

                    String changePath = change.getPath();

                    StartJob(changePath, jobManager);
                });
            }
        }
    }

    public static void StartJob(String changePath, JobManager jobManager) {
        boolean proceed = false;
        for (CAFConstants.CAF_Languages lang : CAFConstants.CAF_Languages.values()) {
            if (changePath.equals(CAFConstants.CONTENT_ROOT
                    + CAFConstants.BACKSLASH
                    + lang.name().toLowerCase()
                    + CAFConstants.BACKSLASH
                    + CAFConstants.SEARCH
                    + CAFConstants.BACKSLASH
                    + JcrConstants.JCR_CONTENT)) {
                proceed = true;
                break;
            }
        }
        if (proceed) {
            Map<String, Object> message = new HashMap<>();
            message.put(CAFConstants.NODE_PATH, changePath);

            jobManager.addJob(CAFConstants.TOPIC_COPY_TAGS_TO_HOMEPAGES, message);
        }
    }
}