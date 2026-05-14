package com.nbc.ubd.caf.core.jobs.rsg;

import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.ReplicationOptions;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.RSGJobSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFRSGNegativeIndividualPropertyJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF RSG Negative Individual Property Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.RSG_JOB_NEGATIVE_TOPIC})
public class RSGProcessNegativeJobConsumer implements JobConsumer {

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
            logger.debug(CAFConstants.LOG_PREFIX_STARTED + "RSG Negative Property Job started");

            if (!config.getRsgEnabled().equalsIgnoreCase("true")) {
                logger.info(CAFConstants.LOG_PREFIX_FAILED + "RSG jobs are not enabled in config, not set to true. canceling job.");
                return JobResult.CANCEL;
            } else {

                final int jobNumber = job.getProperty(CAFConstants.RSG_MESSAGE_JOB_NUMBER, int.class);
                final int jobNumberTotal = job.getProperty(CAFConstants.RSG_MESSAGE_JOB_NUMBER_TOTAL, int.class);
                final String propertyCUGFriendlyName = job.getProperty(CAFConstants.RSG_MESSAGE_PROPERTY_NAME, String.class);
                final String propertyCUGName = job.getProperty(CAFConstants.RSG_MESSAGE_PROPERTY_GROUP_AUTHORIZABLE_ID, String.class);
                final boolean doReplication = config.isDoReplication() && job.getProperty(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, Boolean.class);

                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "starting individual negative RSG job {} of {} for property group {} with name {}. Job id {}",
                        jobNumber, jobNumberTotal, propertyCUGFriendlyName, propertyCUGName, job.getId());
                long negativeJobStartTime = System.currentTimeMillis();

                try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                    // get values from job message envelope
                    boolean readAccessAllowed = job.getProperty(CAFConstants.RSG_MESSAGE_READ_ACCESS_ALLOWED, boolean.class);

                    if (readAccessAllowed) { // redundant but safe check
                        logger.error(CAFConstants.LOG_PREFIX_ERROR + "read access is allowed for this property, but currently in negative job. Failing job id {}", job.getId());
                        return JobResult.FAILED;
                    } else {

                        String[] arCompanies = job.getProperty(CAFConstants.COMMA_DELIMITED_COMPANY_GROUPS_TO_KEEP, String[].class);

                        replicationOptions = new ReplicationOptions();
                        replicationOptions.setSynchronous(false);

                        /** START PROPERTY CUG PROCESSING **/
                        /** get the property group based on the property ID. CUG name format is "automated_property_{propertyId}"
                         * if the CUG is applied to a folder and that folder does not have the RSG ID on it, remove the folder from the CUG set
                         */
                        Group propertyCUG = getPropertyGroup(propertyCUGName, serviceResourceResolver);

                        /** START COMPANY CUG PROCESSING **/
                        int numCompaniesRemoved = processCompanyCUGs(arCompanies, propertyCUGName, propertyCUG, doReplication, serviceResourceResolver);

                        long negativeEstimatedTime = System.currentTimeMillis() - negativeJobStartTime;

                        logger.info(CAFConstants.LOG_PREFIX_COMPLETED + "finished processing negative job number {} of {} for property group {} with name {} in {} milliseconds. company groups removed from property: {}. Job id {}",
                                jobNumber, jobNumberTotal, propertyCUGFriendlyName, propertyCUGName,
                                negativeEstimatedTime,
                                numCompaniesRemoved, job.getId());
                    }

                } catch (RepositoryException | ReplicationException e) {
                    logger.error(CAFConstants.LOG_PREFIX_ERROR + "job id " + job.getId() + " rsg negative job processing error", e);
                    return JobResult.CANCEL;
                }
            }
        }

        logger.debug(CAFConstants.LOG_PREFIX_COMPLETED + "rsg negative property job id {} completed", job.getId());
        return JobResult.OK;
    }

    private Group getPropertyGroup(String propertyCUGName, ResourceResolver serviceResourceResolver) throws RepositoryException {

        UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

        Group propertyCUG = (Group) userManager.getAuthorizable(propertyCUGName);

        return propertyCUG;
    }

    private int processCompanyCUGs(String[] arCompanies, String propertyCUGName, Group propertyCUG, boolean doReplication, ResourceResolver serviceResourceResolver) throws RepositoryException, ReplicationException {

        if (null == propertyCUG) {
            logger.error(CAFConstants.LOG_PREFIX_ERROR + "property CUG {} not found", propertyCUGName);
            return 0;
        }

        List<String> companyRsgIdsToKeep = new ArrayList<>();

        if (null != arCompanies && arCompanies.length > 0) {
            String delim = CAFConstants.STRING_DELIMITER_LEVEL_1;

            for (String strCompanyDetails : arCompanies) {
                String[] companyDetails = strCompanyDetails.split(delim);
                String companyRsgId = companyDetails[0];
                companyRsgIdsToKeep.add(companyRsgId);
            }
        }

        List<String> companyAEMIdsToRemove = new ArrayList<>();
        List<Group> companyCUGsToMakeInactive = new ArrayList<>();
        
        // iterate through members and remove any automated_company_x groups not in the list to keep
        Iterator<Authorizable> itMembers = propertyCUG.getMembers();
        List<String> persistingCompanyGroups = new ArrayList<>();
        while (itMembers.hasNext()) {

            Authorizable member = itMembers.next();
            String authorizableId = member.getID();

            if (member.isGroup() && authorizableId.startsWith(CAFConstants.COMPANY_CUG_NAME_PREFIX)) {
                // is this group's RSG id (parsed from the authorizableId property) in the list of in-term companies for this property?
                String companyRsgId = StringUtils.substringAfterLast(member.getID(), CAFConstants.UNDERSCORE);
                if (!companyRsgIdsToKeep.contains(companyRsgId)) {
                    companyAEMIdsToRemove.add(member.getID());
                    companyCUGsToMakeInactive.add((Group) member);
                }
                else {
                    persistingCompanyGroups.add(authorizableId);
                }
            }
        }

        // remove company groups from property group in bulk
        if (companyAEMIdsToRemove.size() > 0) {
            Session session = serviceResourceResolver.adaptTo(Session.class);

            propertyCUG.removeMembers(companyAEMIdsToRemove.toArray(new String[companyAEMIdsToRemove.size()]));

            session.refresh(true);
            session.save();

            if (doReplication) {
                replicator.replicate(session, ReplicationActionType.ACTIVATE, propertyCUG.getPath(), replicationOptions);
            }

            logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} company groups removed from property group {}. Groups removed: {}", companyAEMIdsToRemove.size(), propertyCUGName, companyAEMIdsToRemove);

            // deactivate and delete company groups if they have no in-term contracts
            for (Group companyCUGToMakeInactive : companyCUGsToMakeInactive) {
                String pathToRemove = companyCUGToMakeInactive.getPath();

                String companyCUGId = companyCUGToMakeInactive.getID();
                Value[] companyCUGNameValue = companyCUGToMakeInactive.getProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME);
                String companyCUGDisplayName = "null";
                if (null != companyCUGNameValue && null != companyCUGNameValue[0]) {
                    companyCUGDisplayName = companyCUGNameValue[0].getString();
                }

                // deactivate
                replicator.replicate(session, ReplicationActionType.DEACTIVATE, pathToRemove, replicationOptions);

                // mark as INACTIVE in the display name (if not already set)
                ValueFactory valueFactory = session.getValueFactory();
                Value cafGroupStatusValue = valueFactory.createValue(CAFConstants.STATE_INACTIVE, PropertyType.STRING);
                companyCUGToMakeInactive.setProperty(CAFConstants.DOTSLASH +
                        CAFConstants.PROFILE +
                        CAFConstants.BACKSLASH +
                        CAFConstants.CAF_CUG_STATUS_PROPERTY, cafGroupStatusValue);

                session.refresh(true);
                session.save();

                logger.info("deactivated and set {} as {} for company CUG with no active contracts: {} with id {}", CAFConstants.CAF_CUG_STATUS_PROPERTY, CAFConstants.STATE_INACTIVE, companyCUGDisplayName, companyCUGId);
            }
        }

        logger.info("number of company groups remaining on property group {}: {}", propertyCUGName, persistingCompanyGroups.size());
        logger.debug("list of company groups remaining on property group {}: {}", propertyCUGName, persistingCompanyGroups);

        return companyAEMIdsToRemove.size();
    }

}