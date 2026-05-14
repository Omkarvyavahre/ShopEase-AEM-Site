package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.Workflow;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.dam.api.DamConstants;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.config.SetHierarchicalTagValuesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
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
import java.util.ArrayList;
import java.util.List;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Set hierarchical asset values, if not already set" })
public class SetHierarchicalTagValuesOnAsset implements WorkflowProcess {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient SetHierarchicalTagValuesConfig setHierarchicalTagValuesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public void execute(WorkItem workItem, WorkflowSession workflowSession, MetaDataMap args) throws WorkflowException {

        Workflow workflow = workItem.getWorkflow();
        String itemPath = workItem.getContentPath();

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            if (setHierarchicalTagValuesConfig.isDisable_execution()) {
                logger.info("workflow process step is disabled via event var. exiting");
                return;
            }

            try (final ResourceResolver workflowResourceResolver = workflowSession.adaptTo(ResourceResolver.class)) {

                logger.debug("running for {}", itemPath);

                if (null == workflowResourceResolver) {
                    String msg = "Resource resolver is null";
                    logger.error(msg);
                    throw new WorkflowException(msg);
                }

                Resource changedResource = workflowResourceResolver.getResource(itemPath);

                if (null != changedResource) {
                    Node changedNode = changedResource.adaptTo(Node.class);

                    if (null != changedNode) {
                        Node objectTopNode = changedNode.getParent().getParent();

                        if (objectTopNode.isNodeType(DamConstants.NT_DAM_ASSET)) {

                            Node metadataNode = changedNode;

                            // set asset category, based on asset type
                            ReturnObject r = assignParentValues(metadataNode, CAFConstants.CAF_PROPERTY_ASSET_TYPE, CAFConstants.CAF_PROPERTY_ASSET_CATEGORY, 2, workItem);
                            metadataNode = r.getMetadataNode();

                            if (r.getAnyUpdate()) {
                                logger.debug("{} update needed for {}", itemPath, CAFConstants.CAF_PROPERTY_ASSET_CATEGORY);
                            }

                            // set assettype-auto, based on assettype
                            r = assignParentValues(metadataNode, CAFConstants.CAF_PROPERTY_ASSET_TYPE, CAFConstants.CAF_PROPERTY_ASSET_TYPE_AUTOMATED, 3, workItem);
                            metadataNode = r.getMetadataNode(); //NOSONAR

                            if (r.getAnyUpdate()) {
                                logger.debug("update needed for {}: {}", itemPath, CAFConstants.CAF_PROPERTY_REGIONS);
                            }

                            // set regions, based on regions-countries
                            r = assignParentValues(metadataNode, CAFConstants.CAF_PROPERTY_REGIONS_COUNTRIES, CAFConstants.CAF_PROPERTY_REGIONS, 2, workItem);
                            metadataNode = r.getMetadataNode(); //NOSONAR

                            if (r.getAnyUpdate()) {
                                logger.debug("update needed for {}: {}", itemPath, CAFConstants.CAF_PROPERTY_REGIONS);
                            }
                        }
                    }
                }

                logger.debug("exiting for {}", itemPath);

            } catch (RepositoryException e) {
                logger.error("error processing " + itemPath, e);
                workflowSession.terminateWorkflow(workflow);
            }
        }
    }

    private ReturnObject assignParentValues(Node metadataNode, String originalPropertyName, String newPropertyName, int parentDepth, WorkItem workItem) throws RepositoryException {
        ReturnObject r = new ReturnObject();

        if (null != metadataNode) {

            String[] newTagValues = null;
            Value[] currentNewTagValues = null;
            Value[] originalPropertyValues = null;

            if (metadataNode.hasProperty(originalPropertyName)) {
                try {
                    Property property = metadataNode.getProperty(originalPropertyName);
                    if (null != property) {
                        originalPropertyValues = property.getValues();
                    }
                } catch (RepositoryException exNoValue) {
                    logger.error("exception for " + metadataNode.getPath(), exNoValue);
                }
            }

            if (metadataNode.hasProperty(newPropertyName)) {
                try {
                    Property property = metadataNode.getProperty(newPropertyName);
                    if (null != property) {
                        currentNewTagValues = property.getValues();
                    }
                } catch (RepositoryException exNoValue) {
                    logger.error("error for " + metadataNode.getPath(), exNoValue);
                }
            } else if (null != originalPropertyValues) {
                r.setAnyUpdate(true);
            }

            if (null == originalPropertyValues && null == currentNewTagValues) {
                r.setMetadataNode(metadataNode);
                return r;
            }

            if (null != originalPropertyValues) {
                List<String> newValuesList = new ArrayList<>();

                for (Value value : originalPropertyValues) {
                    if (null != value) {
                        try {
                            String valueString = value.getString();
                            String[] parts = valueString.split("/");
                            if (parts.length > parentDepth) {
                                String newValueString = parts[0].concat("/").concat(parts[1]);
                                if (!newValuesList.contains(newValueString)) {
                                    newValuesList.add(newValueString);
                                }
                            } else if (parts.length == parentDepth) {
                                if (!newValuesList.contains(valueString)) {
                                    newValuesList.add(valueString);
                                }
                            }
                        } catch (RepositoryException noParse) {
                            logger.error("error in asset metadata listener for " + metadataNode.getPath(), noParse);
                        }
                    }
                }

                newTagValues = newValuesList.toArray(new String[0]);
            }

            r.setAnyUpdate(!CAFUtils.checkArrayEquality(newTagValues, currentNewTagValues));

            if (r.getAnyUpdate()) {
                metadataNode.setProperty(newPropertyName, newTagValues);
                workItem.getWorkflowData().getMetaDataMap().put(CAFConstants.CAF_WORKFLOW_VARIABLE_METADATA_UPDATED, true);
                logger.debug("updating {}", newPropertyName);
            }

            r.setMetadataNode(metadataNode);
        }

        return r;
    }

    private static class ReturnObject {
        private Node MetadataNode = null;
        private boolean AnyUpdate = false;

        public Node getMetadataNode() {
            return MetadataNode;
        }

        public void setMetadataNode(Node metadataNode) {
            MetadataNode = metadataNode;
        }

        public boolean getAnyUpdate() {
            return AnyUpdate;
        }

        public void setAnyUpdate(boolean anyUpdate) {
            AnyUpdate = anyUpdate;
        }
    }
}