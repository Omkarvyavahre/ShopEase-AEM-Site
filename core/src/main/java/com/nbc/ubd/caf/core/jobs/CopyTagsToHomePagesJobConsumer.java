package com.nbc.ubd.caf.core.jobs;

import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.config.RSGJobSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.apache.sling.event.jobs.consumer.JobExecutor;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import javax.jcr.nodetype.PropertyDefinition;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFCopySearchTagsToHomePagesJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Copy Tags to HomePages Job Consumer",
                JobExecutor.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_COPY_TAGS_TO_HOMEPAGES})
public class CopyTagsToHomePagesJobConsumer implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient RSGJobSettingsConfig config;

    @Reference
    private transient JobManager jobManager;

    @Override
    public JobResult process(Job job) {
        // AEM aaCS best practices require node changes that are not in /home/users to be done from author and replicated forward
        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            logger.info(CAFConstants.LOG_PREFIX_STARTED + "job started: copy tags from search page to home pages");

            String searchPagePath = job.getProperty(CAFConstants.NODE_PATH, String.class);

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

                Session session = serviceResourceResolver.adaptTo(Session.class);
                if (null != session) {

                    String searchPageTagsNodePath = searchPagePath
                            + CAFConstants.BACKSLASH
                            + CAFConstants.TAGS_NODE_RELPATH;

                    Node sourceNode = session.getNode(searchPageTagsNodePath);
                    if (null != sourceNode) {

                        // repeat for each supported language
                        for (CAFConstants.CAF_Languages language : CAFConstants.CAF_Languages.values()) {

                            String destinationParentNodePath = CAFConstants.CONTENT_ROOT
                                    + CAFConstants.BACKSLASH
                                    + language.name().toLowerCase()
                                    + CAFConstants.BACKSLASH
                                    + JcrConstants.JCR_CONTENT
                                    + CAFConstants.BACKSLASH
                                    + CAFConstants.TAGS_NODE_RELPATH;

                            if (session.nodeExists(destinationParentNodePath)) {
                                Node destinationParentNode = session.getNode(destinationParentNodePath);

                                // delete tags nodes in the destination
                                NodeIterator nodes = destinationParentNode.getNodes();
                                if (null != nodes) {
                                    boolean nodeDeleted = false;
                                    while (nodes.hasNext()) {
                                        Node node = nodes.nextNode();
                                        if (isCorrectType(node)) {
                                            node.remove();
                                            nodeDeleted = true;
                                        }
                                    }

                                    if (nodeDeleted) {
                                        session.refresh(true);
                                        session.save();
                                    }
                                }

                                // copy nodes
                                nodes = sourceNode.getNodes();

                                if (null != nodes) {
                                    boolean nodeCopied = false;
                                    while (nodes.hasNext()) {
                                        Node node = nodes.nextNode();
                                        if (isCorrectType(node)) {

                                            destinationParentNode.addNode(node.getName(), node.getPrimaryNodeType().getName());
                                            Node newNode = destinationParentNode.getNode(node.getName());

                                            // Copy properties
                                            for (PropertyIterator it = node.getProperties(); it.hasNext(); ) {
                                                Property property = it.nextProperty();
                                                PropertyDefinition propertyDefinition = property.getDefinition();
                                                if (!propertyDefinition.isProtected()) {
                                                    if (property.isMultiple()) {
                                                        newNode.setProperty(property.getName(), property.getValues());
                                                    }
                                                    else {
                                                        newNode.setProperty(property.getName(), property.getValue());
                                                    }
                                                }
                                            }

                                            nodeCopied = true;
                                        }
                                    }

                                    if (nodeCopied) {
                                        session.refresh(true);
                                        session.save();
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (RepositoryException e) {
                logger.warn("could not copy nodes for search page {}", searchPagePath, e);
                return JobResult.CANCEL;
            }
        }

        return JobConsumer.JobResult.OK;
    }

    private boolean isCorrectType(Node node) throws RepositoryException {

        String _prop = JcrResourceConstants.SLING_RESOURCE_TYPE_PROPERTY;

        return node.hasProperty(_prop)
                && (node.getProperty(_prop).getString()
                .equals(CAFConstants.TAGS_COMPONENT_RESOURCETYPE)
                || node.getProperty(_prop).getString()
                .equals(CAFConstants.TAGS_COMPONENT_AUTO_RESOURCETYPE)
                || node.getProperty(_prop).getString()
                .equals(CAFConstants.PROPERTY_COMPONENT_RESOURCETYPE));
    }
}