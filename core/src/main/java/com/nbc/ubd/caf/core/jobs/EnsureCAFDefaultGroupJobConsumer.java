package com.nbc.ubd.caf.core.jobs;

import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFEnsureCAFDefaultGroup",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "Ensure CAF Default Group Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_ENSURE_CAF_DEFAULT_GROUP})
public class EnsureCAFDefaultGroupJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        if (this.runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {

            String userNodePath = job.getProperty(CAFConstants.USER_NODE_PATH, String.class);

            if (StringUtils.isEmpty(userNodePath)) {
                logger.debug("user node path not provided. Job ending.");
            } else {
                ensureCAFDefaultGroup(userNodePath);
            }

        }

        return JobResult.OK;
    }

    private void ensureCAFDefaultGroup(String userNodePath) {

        // if a profile node, go back one level
        if (userNodePath.endsWith(CAFConstants.BACKSLASH + CAFConstants.PROFILE)) {
            userNodePath = userNodePath.replaceAll(CAFConstants.BACKSLASH + CAFConstants.PROFILE, "");
        }

        String userId = "";
        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

            Resource resource = serviceResourceResolver.getResource(userNodePath);
            if (null != resource) {

                if (CAFUtils.isLastModifiedByNoTriggerAccount(resource)) {
                    return;
                }

                Session session = serviceResourceResolver.adaptTo(Session.class);
                if (null != session) {
                    UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                    if (null != userManager) {
                        User user = (User) userManager.getAuthorizableByPath(userNodePath);

                        if (null != user) {

                            userId = user.getID();

                            if (!CAFUtils.isCAFUser(userNodePath, userId)) {
                                return;
                            }

                            Group cafDefaultGroup = (Group) userManager.getAuthorizable(CAFConstants.CAF_DEFAULT_GROUP_ID);
                            if (null != cafDefaultGroup && !CAFUtils.UserAndGroupUtils.recursiveIsMember(cafDefaultGroup, user)) {// !cafDefaultGroup.isMember(user)) {
                                logger.info("user {} being added to CAF_DEFAULT group directly on publish", userId);
                                cafDefaultGroup.addMember(user);
                                session.refresh(true);
                                session.save();
                            }
                        }
                    }
                }
            }
        } catch (RepositoryException e) {
            logger.warn("could not save user node for " + userId, e);
        }
    }
}