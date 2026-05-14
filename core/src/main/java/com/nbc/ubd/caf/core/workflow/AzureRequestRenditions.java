package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Request Renditions from Azure" })
public class AzureRequestRenditions implements WorkflowProcess {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public void execute(WorkItem workItem, WorkflowSession workflowSession, MetaDataMap args) throws WorkflowException {

        String itemPath = workItem.getContentPath();

        logger.debug("running for {}", itemPath);

        if (itemPath.startsWith(CAFConstants.CAF_DAM_ROOT)) {

                if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

                    Map<String, Object> message = new HashMap<>();
                    message.put(CAFConstants.NODE_PATH,
                            itemPath.replaceAll(CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA,
                                    ""));

                    jobManager.addJob(CAFConstants.TOPIC_AZURE_REQUEST_RENDITIONS, message);

                    logger.debug("azure renditions job created for {}", itemPath);
                }
        }
    }
}