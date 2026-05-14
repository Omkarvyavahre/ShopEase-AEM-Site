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

@Component(service = JobConsumer.class,
        immediate = true, name="CAFRSGInactivateIndividualCompanyJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF RSG Inactivate Individual Company Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.RSG_JOB_INACTIVATE_COMPANY_TOPIC})
public class RSGProcessInactivateCompanyJobConsumer implements JobConsumer {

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
            logger.debug(CAFConstants.LOG_PREFIX_STARTED + "RSG Inactivate Company Job started");

            if (!config.getRsgEnabled().equalsIgnoreCase("true")) {
                logger.info(CAFConstants.LOG_PREFIX_FAILED + "RSG jobs are not enabled in config, not set to true. canceling job.");
                return JobResult.CANCEL;
            } else {

                final int jobNumber = job.getProperty(CAFConstants.RSG_MESSAGE_JOB_NUMBER, int.class);
                final int jobNumberTotal = job.getProperty(CAFConstants.RSG_MESSAGE_JOB_NUMBER_TOTAL, int.class);
                final String companyCUGDisplayName = job.getProperty(CAFConstants.RSG_MESSAGE_COMPANY_NAME, String.class);
                final String companyCUGId = job.getProperty(CAFConstants.RSG_MESSAGE_COMPANY_GROUP_AUTHORIZABLE_ID, String.class);
                final String companyGroupNodePath = job.getProperty(CAFConstants.NODE_PATH, String.class);
                final boolean doReplication = config.isDoReplication() && job.getProperty(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, Boolean.class);

                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "starting individual inactivate RSG company group job {} of {} for property group {} with name {}. Job id {}",
                        jobNumber, jobNumberTotal, companyCUGDisplayName, companyCUGId, job.getId());
                long inactivateCompanyJobStartTime = System.currentTimeMillis();

                try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                    boolean readAccessAllowed = job.getProperty(CAFConstants.RSG_MESSAGE_READ_ACCESS_ALLOWED, boolean.class);

                    if (readAccessAllowed) { // redundant but safe check
                        logger.error(CAFConstants.LOG_PREFIX_ERROR + "read access is allowed for this company, but currently in inactivate job. Failing job id {}", job.getId());
                        return JobResult.FAILED;
                    } else {

                        UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                        Session session = serviceResourceResolver.adaptTo(Session.class);

                        Authorizable companyCUGToMakeInactive = userManager.getAuthorizable(companyCUGId);

                        if (null == companyCUGToMakeInactive) {
                            logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "company {} with id {} not in term and does not have a matching CUG in AEM. Ignoring.",
                                    companyCUGDisplayName, companyCUGId);
                        } else {
                            String pathToDeactivate = companyCUGToMakeInactive.getPath();

                            if (doReplication) {
                                // deactivate (regardless of if activated)
                                replicator.replicate(session, ReplicationActionType.DEACTIVATE, pathToDeactivate, replicationOptions);
                                logger.info("deactivated company CUG with no active contracts: {} with id {}", companyCUGDisplayName, companyCUGId);
                            }

                            // mark as INACTIVE in the display name (if not already set)
                            // check if company is set as INACTIVE and needs updating to ACTIVE
                            Value[] existingCafGroupStatusValue = companyCUGToMakeInactive.getProperty(CAFConstants.DOTSLASH
                                    + CAFConstants.PROFILE
                                    + CAFConstants.BACKSLASH
                                    + CAFConstants.CAF_CUG_STATUS_PROPERTY);

                            String existingCafGroupStatus = "";

                            if (null != existingCafGroupStatusValue && null != existingCafGroupStatusValue[0]) {

                                existingCafGroupStatus = existingCafGroupStatusValue[0].getString();
                            }

                            if (StringUtils.isEmpty(existingCafGroupStatus) || !existingCafGroupStatus.equalsIgnoreCase(CAFConstants.STATE_INACTIVE)) {
                                ValueFactory valueFactory = session.getValueFactory();
                                Value cafGroupStatusValue = valueFactory.createValue(CAFConstants.STATE_INACTIVE, PropertyType.STRING);
                                companyCUGToMakeInactive.setProperty(CAFConstants.DOTSLASH +
                                        CAFConstants.PROFILE +
                                        CAFConstants.BACKSLASH +
                                        CAFConstants.CAF_CUG_STATUS_PROPERTY, cafGroupStatusValue);

                                session.refresh(true);
                                session.save();

                                logger.info("set {} as {} for company CUG with no active contracts: {} with id {}",
                                        CAFConstants.CAF_CUG_STATUS_PROPERTY,
                                        CAFConstants.STATE_INACTIVE,
                                        companyCUGDisplayName, companyCUGId);
                            }
                        }
                    }

                    long inactiveCompanyEstimatedTime = System.currentTimeMillis() - inactivateCompanyJobStartTime;

                    logger.info(CAFConstants.LOG_PREFIX_COMPLETED + "finished processing inactivate company job number {} of {} for company group {} with name {} in {} ms. Job id {}",
                            jobNumber, jobNumberTotal, companyCUGDisplayName, companyCUGId,
                            inactiveCompanyEstimatedTime,
                            job.getId());

                } catch (RepositoryException | ReplicationException e) {
                    logger.error(CAFConstants.LOG_PREFIX_ERROR + "job id " + job.getId() + " rsg negative job processing error", e);
                    return JobResult.CANCEL;
                }
            }
        }

        logger.debug(CAFConstants.LOG_PREFIX_COMPLETED + "rsg inactivate company job id {} completed", job.getId());
        return JobResult.OK;
    }
}