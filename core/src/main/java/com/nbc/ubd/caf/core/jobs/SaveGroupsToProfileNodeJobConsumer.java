package com.nbc.ubd.caf.core.jobs;

import com.nbc.ubd.caf.core.config.PublishUserAddedChangedListenerConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.User;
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
import java.util.List;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFSaveGroupsToProfileNode",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "Save Groups to Profile Node Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_SAVE_GROUPS_TO_PROFILE_NODE})
public class SaveGroupsToProfileNodeJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient PublishUserAddedChangedListenerConfig listenerConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        if (this.runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {

            if (listenerConfig.isDisable_save_groups()) {
                logger.info("job is disabled via event var. exiting");
                return JobResult.CANCEL;
            }

            String userNodePath = job.getProperty(CAFConstants.USER_NODE_PATH, String.class);

            if (StringUtils.isEmpty(userNodePath)) {
                logger.debug("user node path not provided. Job ending.");
                return JobResult.CANCEL;
            }
            else {

                logger.debug("job started to add groups to user profile node for {}", userNodePath);
                try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                    saveGroupMembershipsToProfile(serviceResourceResolver, userNodePath);

                } catch (RepositoryException e) {
                    logger.error("error updating for user at node " + userNodePath, e);
                    return JobResult.CANCEL;
                }
            }

        }

        return JobResult.OK;
    }

    private void saveGroupMembershipsToProfile(ResourceResolver serviceResourceResolver, String userNodePath) throws RepositoryException {

        boolean hasChanges = false;

        // if a profile node, go back one level
        if (userNodePath.endsWith(CAFConstants.BACKSLASH + CAFConstants.PROFILE)) {
            userNodePath = userNodePath.replaceAll(CAFConstants.BACKSLASH + CAFConstants.PROFILE, "");
        }

        Session session = serviceResourceResolver.adaptTo(Session.class);
        assert session != null;
        UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
        assert userManager != null;
        User user = (User) userManager.getAuthorizableByPath(userNodePath);

        if (null != user) {

            String userId = user.getID();

            if (!CAFUtils.isCAFUser(userNodePath, userId)) {
                return;
            }

            Node profileNode = session.getNode(user.getPath() + CAFConstants.BACKSLASH + CAFConstants.PROFILE);
            if (null != profileNode) {

                List<String> groupsUserIsIn = CAFUtils.UserAndGroupUtils.recursivelyListGroups(user);
                String[] valueToSave = CAFUtils.listToStringArray(groupsUserIsIn);

                if (!profileNode.hasProperty(CAFConstants.PROFILE_GROUPS_LIST)) {
                    if (null != valueToSave && valueToSave.length > 0) {
                        hasChanges = true;
                        logger.debug("user {}'s profile node does not contain the {} property.", userId, CAFConstants.PROFILE_GROUPS_LIST);
                    }
                }
                else {
                    Property propGroupsList = profileNode.getProperty(CAFConstants.PROFILE_GROUPS_LIST);
                    if (propGroupsList.isMultiple()) {

                        Value[] currentGroupsOnProfileNode = propGroupsList.getValues();
                        if (null != currentGroupsOnProfileNode) {
                            if (!CAFUtils.valueArrayAndStringArrayHaveSameItems(currentGroupsOnProfileNode, valueToSave, false)) {
                                hasChanges = true;
                                logger.debug("user {}'s profile node groups do not match their actual AEM groups.", userId);
                            }
                        }

                    } else {

                        logger.debug("user {}'s profile node {} property is not multiple. Attempting to reconcile.", userId, CAFConstants.PROFILE_GROUPS_LIST);
                        if (groupsUserIsIn.size() > 0) {
                            if (groupsUserIsIn.size() > 1) {
                                hasChanges = true;
                            } else { // == 1 here
                                Value currentSingleGroupOnProfileNode = propGroupsList.getValue();
                                if (null != currentSingleGroupOnProfileNode) {
                                    String newGroup = groupsUserIsIn.get(0);
                                    String currentGroup = currentSingleGroupOnProfileNode.getString();
                                    if (!newGroup.equalsIgnoreCase(currentGroup)) {
                                        hasChanges = true;
                                        logger.debug("user {}'s profile node groups do not match their actual AEM groups.", userId);
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasChanges) {
                    CAFUtils.setPropertyOnStringArrayProperty(profileNode, CAFConstants.PROFILE_GROUPS_LIST, valueToSave);
                    CAFUtils.addLastModifiedBy(session, profileNode);
                    session.refresh(true);
                    session.save();
                    logger.info("user {} group membership updated on profile node", userId);
                }
            }
        }
    }

}