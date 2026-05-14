package com.nbc.ubd.caf.core.listeners;

import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.propertytypes.ServiceDescription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component(service = ResourceChangeListener.class,
        immediate = true,
        property = {
                ResourceChangeListener.PATHS + "=" + CAFConstants.CAF_DAM_ROOT,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_ADDED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_CHANGED
        }
)
@ServiceDescription("listen on changes to CAF tags")
public class FontsAddedInDAMListener implements ResourceChangeListener {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public void onChange(List<ResourceChange> changes) {

        if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            for (ResourceChange change : changes) {

                final String path = change.getPath();

                if (!path.endsWith("/metadata")) {
                    continue;
                }

                Map<String, Object> message = new HashMap<>();
                message.put(CAFConstants.NODE_PATH, path);

                jobManager.addJob(CAFConstants.TOPIC_AZURE_UPDATE_FONTS, message);
            }
        }
    }
}
