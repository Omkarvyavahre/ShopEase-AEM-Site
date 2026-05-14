package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.Workflow;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.dam.api.DamConstants;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.config.SetDefaultAssetValuesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import java.util.Calendar;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Set default CAF asset values, if not already set" })
public class SetDefaultAssetValues implements WorkflowProcess {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient SetDefaultAssetValuesConfig setDefaultAssetValuesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public void execute(WorkItem workItem, WorkflowSession workflowSession, MetaDataMap args) throws WorkflowException {

        Workflow workflow = workItem.getWorkflow();
        String itemPath = workItem.getContentPath();

        try (final ResourceResolver workflowResourceResolver = workflowSession.adaptTo(ResourceResolver.class)) {

            if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

                if (setDefaultAssetValuesConfig.isDisable_execution()) {
                    logger.info("workflow process step is disabled via event var. exiting");
                    return;
                }

                if (itemPath.endsWith(CAFConstants.JCR_CONTENT_METADATA)) {

                    logger.debug("running for {}", itemPath);

                    if (null == workflowResourceResolver) {
                        String msg = "Resource resolver is null";
                        logger.error(msg);
                        throw new WorkflowException(msg);
                    }

                    Resource changedResource = workflowResourceResolver.getResource(itemPath);

                    if (null != changedResource) {
                        Node changedNode = changedResource.adaptTo(Node.class);

                        Node objectTopNode = changedNode.getParent().getParent();

                        if (objectTopNode.isNodeType(DamConstants.NT_DAM_ASSET)) {

                            // set asset state if it's null
                            setDefault(itemPath, CAFConstants.CAF_PROPERTY_ASSET_STATE, CAFConstants.STATE_STANDARD, changedNode);

                            // set embargo date if it's null
                            Calendar epoch = Calendar.getInstance();
                            epoch.set(Calendar.YEAR, 1977);
                            epoch.set(Calendar.MONTH, 0);
                            epoch.set(Calendar.DAY_OF_MONTH, 1);
                            epoch.set(Calendar.HOUR_OF_DAY, 12);
                            epoch.set(Calendar.MINUTE, 0);
                            epoch.set(Calendar.SECOND, 0);
                            epoch.set(Calendar.MILLISECOND, 0);

                            setDefault(itemPath, CAFConstants.CAF_PROPERTY_EMBARGOEND, epoch, changedNode);

                            setDefault(itemPath, CAFConstants.CAF_PROPERTY_EMBARGOEND_POD, epoch, changedNode);
                        }
                    }

                    logger.debug("exiting for {}", itemPath);
                }
            }

        } catch (RepositoryException e) {
            logger.error("error processing " + itemPath, e);
            workflowSession.terminateWorkflow(workflow);
        }
    }

    private Node setDefault(String itemPath, String propertyName, Object defaultValue, Node metadataNode) {
        try {
            Value currentValue = null;

            try {
                if (metadataNode.hasProperty(propertyName)) {
                    Property assetStateProperty = metadataNode.getProperty(propertyName);
                    currentValue = assetStateProperty.getValue();
                }
            } catch (RepositoryException exNoValue) {
                logger.error("exception for " + itemPath, exNoValue);
            }

            if (null == currentValue) {
                if (defaultValue instanceof String) {
                    metadataNode.setProperty(propertyName, (String) defaultValue);
                } else if (defaultValue instanceof Calendar) {
                    metadataNode.setProperty(propertyName, (Calendar) defaultValue);
                }
                logger.debug("{} update needed for {}: {}", itemPath, defaultValue, itemPath);
            }
        } catch (RepositoryException nullTag) {
            logger.error("error for " + itemPath, nullTag);
        }

        return metadataNode;
    }
}