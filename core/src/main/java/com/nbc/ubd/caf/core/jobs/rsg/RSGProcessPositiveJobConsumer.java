package com.nbc.ubd.caf.core.jobs.rsg;

import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.ReplicationOptions;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.RSGJobSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.oak.spi.security.principal.PrincipalImpl;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import javax.jcr.query.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFRSGPositiveIndividualPropertyJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF RSG Positive Individual Property Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.RSG_JOB_POSITIVE_TOPIC})
public class RSGProcessPositiveJobConsumer implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient RSGJobSettingsConfig config;

    @Reference
    private transient Replicator replicator;

    private ReplicationOptions replicationOptions;

    @Override
    public JobResult process(Job job) {

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            logger.debug(CAFConstants.LOG_PREFIX_STARTED + "RSG Positive Job with job id {}", job.getId());

            if (!config.getRsgEnabled().equalsIgnoreCase("true")) {
                logger.info(CAFConstants.LOG_PREFIX_FAILED + "Job is not enabled in config, not set to true. canceling job.");
                return JobResult.CANCEL;

            } else {

                long positiveJobStartTime = System.currentTimeMillis();

                final int jobNumber = job.getProperty(CAFConstants.RSG_MESSAGE_JOB_NUMBER, int.class);
                final int jobNumberTotal = job.getProperty(CAFConstants.RSG_MESSAGE_JOB_NUMBER_TOTAL, int.class);
                final String propertyId = job.getProperty(CAFConstants.RSG_MESSAGE_PROPERTY_ID, String.class);
                final String propertyName = job.getProperty(CAFConstants.RSG_MESSAGE_PROPERTY_NAME, String.class);
                final boolean doReplication = config.isDoReplication() && job.getProperty(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, Boolean.class);

                final String propertyCUGName = CAFConstants.PROPERTY_CUG_NAME_PREFIX + propertyId;

                String[] companyIds = job.getProperty(CAFConstants.COMPANY_IDS, String[].class);

                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "starting individual positive RSG job {} of {} for property {} with group {}. Job id {}",
                        jobNumber, jobNumberTotal, propertyName, propertyCUGName, job.getId());

                // get values from job message envelope
                boolean readAccessAllowed = job.getProperty(CAFConstants.RSG_MESSAGE_READ_ACCESS_ALLOWED, boolean.class);

                if (!readAccessAllowed) { // redundant but safe check
                    logger.error(CAFConstants.LOG_PREFIX_FAILED + "read access not allowed, but currently in positive job. Failing job id {}", job.getId());
                    return JobResult.FAILED;
                } else {

                    try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                        UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

                        replicationOptions = new ReplicationOptions();
                        replicationOptions.setSynchronous(false);

                        /** START PROPERTY CUG PROCESSING **/
                        /** get (or create if not found) the property group based on the property ID. Display Name will be A_P_propertyname_propertycode, ID is "automated_property_propertyId"
                         */
                        assert userManager != null;
                        Group propertyCUG = getCreateUpdatePropertyGroup(propertyId, propertyName, propertyCUGName, doReplication, serviceResourceResolver);

                        /** query nt:folder (by rsg id query) and ensure that the property group
                         * is applied to the property folder(s) CUGs list (based on RSG ids on folders).
                         */
                        ensureCUGonPropertyFolder(propertyId, propertyCUGName, serviceResourceResolver);

                        /** START COMPANY CUG PROCESSING **/
                        int numCompaniesAdded = processCompanyCUGs(companyIds, propertyCUGName, propertyCUG, userManager, serviceResourceResolver);

                        long positiveEstimatedTime = System.currentTimeMillis() - positiveJobStartTime;

                        logger.info(CAFConstants.LOG_PREFIX_COMPLETED + "finished processing positive job number {} of {} for property {} with group {} in {} ms. company groups added to property: {}. total Company groups confirmed: {}. Job id {}",
                                jobNumber, jobNumberTotal, propertyName, propertyCUGName,
                                positiveEstimatedTime,
                                numCompaniesAdded, companyIds.length, job.getId());

                    } catch (RepositoryException | IOException | ReplicationException e) {
                        logger.error(CAFConstants.LOG_PREFIX_ERROR + "job id " + job.getId() + " positive rsg processing error, companies input " +
                                        companyIds.toString()
                                                .replaceAll(CAFConstants.STRING_DELIMITER_LEVEL_1, "|")
                                , e);
                        return JobResult.CANCEL;
                    }
                }
            }
        }

        logger.debug(CAFConstants.LOG_PREFIX_COMPLETED + "rsg positive property job id {} completed", job.getId());
        return JobResult.OK;
    }

    private Group getCreateUpdatePropertyGroup(String propertyId, String propertyName, String propertyCUGName, boolean doReplication, ResourceResolver serviceResourceResolver) throws RepositoryException, IOException, ReplicationException {

        logger.debug("in getCreateUpdatePropertyGroup for property group {}", propertyCUGName);

        UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
        Session session = serviceResourceResolver.adaptTo(Session.class);

        assert userManager != null;
        Group propertyCUG = (Group) userManager.getAuthorizable(propertyCUGName);

        boolean hasChanges = false;

        assert session != null;
        ValueFactory valueFactory = session.getValueFactory();

        String _part = "";
        if (!StringUtils.isEmpty(propertyName)) {
            _part = CAFConstants.UNDERSCORE + propertyName;
        }
        String propertyCUGTitle = CAFConstants.PROPERTY_CUG_TITLE_PREFIX
                + _part
                + CAFConstants.UNDERSCORE + propertyId;

        if (null == propertyCUG) {
            // create the group
            String intermediatePath = CAFUtils.getNumericIntermediatePath(CAFConstants.PROPERTY_CUG_INTERMEDIATE_PATH, Integer.parseInt(propertyId));
            PrincipalImpl p = new PrincipalImpl(propertyCUGName);
            propertyCUG = userManager.createGroup(propertyCUGName, p, intermediatePath);

            Value propertyNameValue = valueFactory.createValue(propertyCUGTitle, PropertyType.STRING);
            propertyCUG.setProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME, propertyNameValue);

            session.refresh(true);
            session.save();
            hasChanges = true;

            logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "property CUG created: {}", propertyCUGTitle);
        } else {

            // update the group name with property, if needed
            boolean nameUpdateNeeded = false;
            Value[] propertyNameValue = propertyCUG.getProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME);
            String existingTitle = "null";
            if (null != propertyNameValue && null != propertyNameValue[0]) {
                existingTitle = propertyNameValue[0].getString();
                if (!existingTitle.equals(propertyCUGTitle)) {
                    nameUpdateNeeded = true;
                }
            } else {
                nameUpdateNeeded = true;
            }

            // do save if needed
            if (nameUpdateNeeded) {
                Value newPropertyNameValue = valueFactory.createValue(propertyCUGTitle, PropertyType.STRING);
                propertyCUG.setProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME, newPropertyNameValue);

                session.refresh(true);
                session.save();
                hasChanges = true;
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "property CUG title updated from {} to {}", existingTitle, propertyCUGTitle);
            }
        }

        if (hasChanges && doReplication) {
            logger.debug("replicating property group {} with path {}", propertyCUGName, propertyCUG.getPath());
            replicator.replicate(session, ReplicationActionType.ACTIVATE, propertyCUG.getPath(), replicationOptions);
        }

        return propertyCUG;
    }

    private void ensureCUGonPropertyFolder(String propertyId, String cugToApplyName, ResourceResolver serviceResourceResolver) throws RepositoryException, ReplicationException {

        logger.debug("in ensureCUGonPropertyFolder for property group {}", cugToApplyName);
        Session session = serviceResourceResolver.adaptTo(Session.class);

        RowIterator folderRows = getPropertyFolderNodesByRSGId(Integer.parseInt(propertyId), serviceResourceResolver);

        HashSet<String> originalFolderPaths = new HashSet<>();
        HashSet<String> consolidatedFolderPaths;

        while (folderRows.hasNext()) {
            originalFolderPaths.add(((Row) folderRows.next()).getPath());
        }

        logger.debug("original paths for {}: {}", cugToApplyName, originalFolderPaths);

        // roll up folder paths
        consolidatedFolderPaths = CAFUtils.rollupPathsToNewSet(originalFolderPaths);

        logger.debug("consolidated paths for {}: {}", cugToApplyName, consolidatedFolderPaths);

        for (String folderPath : consolidatedFolderPaths) {

            assert session != null;
            Node folderNode = session.getNode(folderPath);

            if (folderNode.isNodeType(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                    || folderNode.isNodeType(JcrResourceConstants.NT_SLING_FOLDER)) {

                CAFUtils.UserAndGroupUtils.addremoveCUGonPropertyFolder(folderPath,
                        cugToApplyName, serviceResourceResolver,
                        true, runModesConfig.getRunModes().contains(CAFConstants.AUTHOR),
                        replicator);
            }
        }
    }

    public RowIterator getPropertyFolderNodesByRSGId(int rsgId, ResourceResolver serviceResourceResolver) {

        RowIterator folderRows = null;

        String propertyName = CAFConstants.JCR_CONTENT_METADATA
                + CAFConstants.BACKSLASH + CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY;

        String queryString = "SELECT [" + JcrConstants.JCR_PATH.replaceAll("'", "''") + "] FROM [nt:folder] "
                + "WHERE ISDESCENDANTNODE('" + CAFConstants.CAF_DAM_ROOT + "') "
                + "AND "
                + "[" + propertyName + "] = '" + rsgId + "' ";

        logger.debug(CAFConstants.LOG_PREFIX_PROGRESS + "Folder query String {}", queryString);

        try {
            Session session = serviceResourceResolver.adaptTo(Session.class);
            assert session != null;

            QueryManager queryManager = session.getWorkspace().getQueryManager();
            Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
            QueryResult result = query.execute();
            folderRows = result.getRows();

            if (!folderRows.hasNext()) {
                logger.error(CAFConstants.LOG_PREFIX_ERROR + "active contract exists but no folders found with rsg-property-id {}", rsgId);
            }

        } catch (RepositoryException e) {
            String err = CAFConstants.LOG_PREFIX_ERROR + "error determining if the folder already exists for id " + rsgId;
            logger.error(err, ExceptionUtils.getStackTrace(e));
        }

        return folderRows;
    }

    private int processCompanyCUGs(String[] companyIds, String propertyCUGName, Group propertyCUG, UserManager userManager, ResourceResolver serviceResourceResolver) throws RepositoryException, ReplicationException {
        Session session = serviceResourceResolver.adaptTo(Session.class);

        List<String> companyGroupNamesNotAlreadyInPropertyGroup = new ArrayList<>();

        for (String companyId : companyIds) {

            final String companyCUGName = CAFConstants.COMPANY_CUG_NAME_PREFIX + companyId;
            Group companyCUG = (Group) userManager.getAuthorizable(companyCUGName);

            // check to see which allowed members are already in the property group
            if (!CAFUtils.UserAndGroupUtils.recursiveIsMember(propertyCUG, companyCUG)) { //(!propertyCUG.isMember(companyCUG)) {
                companyGroupNamesNotAlreadyInPropertyGroup.add(companyCUGName);
            }
        }

        // add company groups to property group in bulk
        if (!companyGroupNamesNotAlreadyInPropertyGroup.isEmpty()) {
            propertyCUG.addMembers(companyGroupNamesNotAlreadyInPropertyGroup.toArray(new String[0]));

            assert session != null;
            session.refresh(true);
            session.save();

            if (config.isDoReplication()) {
                replicator.replicate(session, ReplicationActionType.ACTIVATE, propertyCUG.getPath(), replicationOptions);
            }

            logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} company groups added to property group {}", companyGroupNamesNotAlreadyInPropertyGroup.size(), propertyCUGName);
        }

        if (logger.isDebugEnabled()) {
            List<String> allAppliedCompanyGroups = new ArrayList<>();
            Iterator<Authorizable> itMembers = propertyCUG.getMembers();
            while (itMembers.hasNext()) {
                Authorizable member = itMembers.next();
                String authorizableId = member.getID();
                if (member.isGroup() && authorizableId.startsWith(CAFConstants.COMPANY_CUG_NAME_PREFIX)) {
                    allAppliedCompanyGroups.add(authorizableId);
                }
            }

            logger.debug("list of company groups on property group {}: {}", propertyCUGName, allAppliedCompanyGroups);
        }

        return companyGroupNamesNotAlreadyInPropertyGroup.size();
    }
}