package com.nbc.ubd.caf.core.jobs;

import com.day.cq.dam.api.DamConstants;
import com.day.cq.workflow.WorkflowException;
import com.day.cq.workflow.WorkflowService;
import com.day.cq.workflow.WorkflowSession;
import com.day.cq.workflow.exec.WorkflowData;
import com.day.cq.workflow.metadata.MetaDataMap;
import com.day.cq.workflow.model.WorkflowModel;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobExecutionContext;
import org.apache.sling.event.jobs.consumer.JobExecutionResult;
import org.apache.sling.event.jobs.consumer.JobExecutor;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Session;

@Component(service = JobExecutor.class,
        immediate = true, name="CAFFolderMetadataPropagationJobExecutor",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Folder Metadata Propagation Job Executor",
                JobExecutor.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_FOLDER_METADATA_PROPAGATION})
public class FolderMetadataPropagationJobExecutor implements JobExecutor {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient WorkflowService workflowService;

    private static final String WORKFLOW_VAR_PATH = "/var/workflow/models/caf-asset-post-processing";

    public JobExecutionResult process(final Job job, JobExecutionContext context) {

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            logger.info(CAFConstants.LOG_PREFIX_STARTED + "Folder Metadata Recursive Propagation Job started");

            String rootFolderPath = job.getProperty(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH, String.class);

            long startTime = System.currentTimeMillis();

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                context.initProgress(1000, 2000);

                Resource rootFolder = serviceResourceResolver.getResource(rootFolderPath);
                if (null != rootFolder) {

                    Resource metadataResource = rootFolder.getChild(CAFConstants.JCR_CONTENT_METADATA);
                    if (null != metadataResource) {
                        ValueMap map = metadataResource.getValueMap();
                        boolean doMainMetadata = false;
                        boolean doWatermarkingMetadata = false;

                        // determine if propagation checkbox is set for first tab
                        if (map.containsKey(CAFConstants.CAF_PROPERTY_PROPAGATE_CAF_TAGS)) {
                            String value = map.get(CAFConstants.CAF_PROPERTY_PROPAGATE_CAF_TAGS, String.class);
                            if (!StringUtils.isEmpty(value)) {
                                doMainMetadata = value.equalsIgnoreCase("true");
                            }
                        }

                        // determine if propagation checkbox is set for watermarking tab
                        if (map.containsKey(CAFConstants.CAF_PROPERTY_PROPAGATE_WATERMARKING_PROFILE)) {
                            String value = map.get(CAFConstants.CAF_PROPERTY_PROPAGATE_WATERMARKING_PROFILE, String.class);
                            if (!StringUtils.isEmpty(value)) {
                                doWatermarkingMetadata = value.equalsIgnoreCase("true");
                            }
                        }

                        if (doMainMetadata || doWatermarkingMetadata) {

                            recurseThroughNodes(rootFolderPath, doMainMetadata, doWatermarkingMetadata, rootFolderPath, serviceResourceResolver, context);

                        } else {
                            logger.debug("nothing to propagate. exiting");
                        }
                    }
                }
            } catch (WorkflowException e) {
                logger.error("error", e);
            }

            long eEstimatedTime = System.currentTimeMillis() - startTime;

            logger.info("completed in {} seconds", System.currentTimeMillis() - eEstimatedTime);

            String completedMsg = CAFConstants.LOG_PREFIX_COMPLETED + "done processing";
            logger.debug(completedMsg);

            context.log(completedMsg);

        }

        String successMsg = "Completed";
        context.log(successMsg);

        return context.result().message(successMsg).succeeded();
    }

    private void recurseThroughNodes(String rootFolderPath, boolean doMainMetadata, boolean doWatermarkingMetadata, String parentResPath, ResourceResolver serviceResourceResolver, JobExecutionContext context) throws WorkflowException {

        context.incrementProgressCount(1);
        context.updateProgress(1000);

        Resource rootFolder = serviceResourceResolver.getResource(parentResPath);
        if (null != rootFolder  && rootFolder.hasChildren()) {

            Iterable<Resource> it = rootFolder.getChildren();

            for (Resource res : it) {
                if (null != res) {

                    String resType = res.getResourceType();
                    String resPath = res.getPath();

                    if (resType.equals(DamConstants.NT_DAM_ASSET)) {

                        // send metadata node path
                        startWorkflow(rootFolderPath, doMainMetadata, doWatermarkingMetadata,resPath + CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA, serviceResourceResolver);
                    }

                    else if ((resType.equals(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                            || resType.equals(JcrResourceConstants.NT_SLING_FOLDER))
                            && !resPath.endsWith(DamConstants.RENDITIONS_FOLDER)) {

                        // send folder path
                        startWorkflow(rootFolderPath, doMainMetadata, doWatermarkingMetadata, resPath, serviceResourceResolver);

                        recurseThroughNodes(rootFolderPath, doMainMetadata, doWatermarkingMetadata, resPath, serviceResourceResolver, context);
                    }
                }
            }
        }
    }

    private void startWorkflow(String rootFolderPath, boolean doMainMetadata, boolean doWatermarkingMetadata, String resPath, ResourceResolver serviceResourceResolver) throws WorkflowException {

        Session session = serviceResourceResolver.adaptTo(Session.class);

        WorkflowSession wfSession = workflowService.getWorkflowSession(session);
        WorkflowModel wfModel = wfSession.getModel(WORKFLOW_VAR_PATH);
        WorkflowData wfData = wfSession.newWorkflowData("JCR_PATH", resPath);
        MetaDataMap mdMap = wfData.getMetaDataMap();
        mdMap.put(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH, rootFolderPath);
        mdMap.put(CAFConstants.CAF_WORKFLOW_VARIABLE_PROPAGATION_CAF_TAGS, doMainMetadata);
        mdMap.put(CAFConstants.CAF_WORKFLOW_VARIABLE_PROPAGATION_WATERMARKING_PROFILE, doWatermarkingMetadata);
        wfSession.startWorkflow(wfModel, wfData, mdMap);
    }
}