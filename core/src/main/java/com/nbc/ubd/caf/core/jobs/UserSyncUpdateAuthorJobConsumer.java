package com.nbc.ubd.caf.core.jobs;

import com.adobe.internal.util.UUID;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.replication.ReplicationException;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.oak.spi.security.principal.PrincipalImpl;
import org.apache.jackrabbit.oak.spi.security.user.UserConstants;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.text.SimpleDateFormat;
import java.util.*;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFUserSyncUpdateAuthor",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "User Sync Update Author Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_USER_SYNC_UPDATE_AUTHOR})
public class UserSyncUpdateAuthorJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            String userNodePath = job.getProperty(CAFConstants.USER_NODE_PATH, String.class);
            String authorizableId = job.getProperty(CAFConstants.AUTHORIZABLE_ID, String.class);
            String strRequestObject = job.getProperty(CAFConstants.JOB_PROPERTY_REQUEST_OBJECT, String.class);

            logger.trace("user node path is {}", userNodePath);
            
            if (StringUtils.isEmpty(userNodePath)) {
                userNodePath = job.getProperty(CAFConstants.NODE_PATH, String.class);
                if (!StringUtils.isEmpty(userNodePath)) {
                    logger.debug("userNodePath not provided. nodePath provided.");
                }
                else {
                    logger.warn("userNodePath not provided. Job ending as failed.");
                    return JobResult.CANCEL;
                }
            }

            if (StringUtils.isEmpty(authorizableId)) {
                logger.warn("authorizableId not provided. Job ending as failed.");
                return JobResult.CANCEL;
            }

            if (StringUtils.isEmpty(strRequestObject)) {
                logger.warn("inbound request object not provided. Job ending as failed.");
                return JobResult.CANCEL;
            }

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {
                logger.trace("job started to update profile node properties on author via user sync for user {}", authorizableId);

                JsonObject requestObject = new Gson().fromJson(strRequestObject, JsonObject.class);
                Session session = serviceResourceResolver.adaptTo(Session.class);

                if (null != session) {

                    // get user if user exists, or create new and move to supplied path, if appropriate
                    getOrCreateAndMoveUser(userNodePath, authorizableId);

                    setUserProperties(session, authorizableId, requestObject, serviceResourceResolver);

                    session.refresh(true);
                    if (session.hasPendingChanges()) {
                        session.save();
                    }
                }

                logger.trace("update on author job finished for user {}", authorizableId);
            } catch (RepositoryException | JsonSyntaxException | ReplicationException e) {
                logger.error("error updating profile properties for user " + authorizableId, e);
                return JobResult.CANCEL;
            }
        }

        return JobResult.OK;
    }

    private boolean setUserProperties(Session session, String authorizableId, JsonObject jObject, ResourceResolver serviceResourceResolver) throws RepositoryException {

        boolean hasChanges = false;

        UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
        assert userManager != null;
        User user = (User) userManager.getAuthorizable(authorizableId);

        if (null == user) {
            logger.error("user is null. not setting properties.");
            return false;
        } else {
            logger.trace("syncing user properties for {}", user.getID());

            // expected to have been statically populated in the request map by the sending publish instance
            List<String> staticExpectedParameters = new ArrayList<>();
            staticExpectedParameters.add(CAFConstants.NODE_PATH);
            staticExpectedParameters.add(UserConstants.REP_AUTHORIZABLE_ID);

            Node userProfileNode = null;

            if (session.nodeExists(user.getPath() + CAFConstants.BACKSLASH + CAFConstants.PROFILE)) {
                userProfileNode = session.getNode(user.getPath() + CAFConstants.BACKSLASH + CAFConstants.PROFILE);
            } else {
                Node parentNode = session.getNode(user.getPath());
                userProfileNode = parentNode.addNode(CAFConstants.PROFILE, JcrConstants.NT_UNSTRUCTURED);
                logger.error("no user profile node for {}. cannot proceed", authorizableId);
            }

            Set<Map.Entry<String, JsonElement>> entrySet = jObject.entrySet();
            for (Map.Entry<String, JsonElement> entry : entrySet) {
                final String propertyNamePair = entry.getKey();

                if (!staticExpectedParameters.contains(propertyNamePair)) {

                    String value = jObject.get(entry.getKey()).getAsString();

                    if (propertyNamePair.contains(CAFConstants.STRING_DELIMITER_LEVEL_1)) {

                        String[] propertyNameParts = propertyNamePair.split(CAFConstants.STRING_DELIMITER_LEVEL_1);
                        int propertyType = Integer.parseInt(propertyNameParts[0]);
                        String propertyName = propertyNameParts[1];

                        if (propertyType == PropertyType.STRING) {

                            String existingValueString = null;
                            Value[] existingValues = null;
                            boolean existingIsMultiple = false;
                            if (userProfileNode.hasProperty(propertyName)) {
                                Property existingProperty = userProfileNode.getProperty(propertyName);
                                if (existingProperty.isMultiple()) {
                                    existingIsMultiple = true;
                                    existingValues = existingProperty.getValues();
                                } else {
                                    existingValueString = existingProperty.getValue().getString();
                                }
                            }

                            // string arrays
                            if (existingIsMultiple || (null != value && value.contains(CAFConstants.STRING_DELIMITER_LEVEL_1))) {

                                String[] valuesArray = value.split(CAFConstants.STRING_DELIMITER_LEVEL_1);
                                if (!CAFUtils.valueArrayAndStringArrayHaveSameItems(existingValues, valuesArray, false)) {

                                    CAFUtils.setPropertyOnStringArrayProperty(userProfileNode, propertyName, valuesArray);
                                    hasChanges = true;
                                }
                            }
                            // single strings
                            else {
                                if (null != value && !value.equals(existingValueString)) {
                                    userProfileNode.setProperty(propertyName, value);
                                    hasChanges = true;
                                }
                            }

                        } else if (propertyType == PropertyType.DATE) {

                            SimpleDateFormat sdf = new SimpleDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT);

                            String existingDateString = null;
                            if (userProfileNode.hasProperty(propertyName)) {
                                Property existingProperty = userProfileNode.getProperty(propertyName);
                                Calendar existingDate = existingProperty.getDate();
                                if (null != existingDate) {
                                    existingDateString = sdf.format(existingDate);
                                }
                            }

                            if (null != existingDateString && !existingDateString.equals(value)) {
                                Value dt = session.getValueFactory().createValue(value);
                                userProfileNode.setProperty(CAFConstants.SAVED_SEARCH_LASTSAVEDQUERYDATE, dt);
                                hasChanges = true;
                            }
                        }
                    }
                }
            }
        }

        if (hasChanges) {
            logger.debug("properties being updated for user {}", authorizableId);
        } else {
            logger.trace("no properties to change for user {}", authorizableId);
        }

        return hasChanges;
    }

    private User getOrCreateAndMoveUser(String pathToMoveUserTo, String authorizableId) throws RepositoryException, ReplicationException {

        User user = null;

        // get user if exists, otherwise create the user... then move the user so that it has the same user node path as on publish
        // use the no-trigger resolver to prevent caf listeners from taking action on the new user account
        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

            Session session = serviceResourceResolver.adaptTo(Session.class);
            if (null != session) {

                UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                assert userManager != null;
                user = (User) userManager.getAuthorizable(authorizableId);

                if (null != user) {

                    if (user.getPath().equals(pathToMoveUserTo)) {
                        logger.trace("user {} found at correct path {}", authorizableId, user.getPath());
                    } else {
                        if (pathToMoveUserTo.contains(CAFConstants.SSO_USERS_INTERMEDIATE_PATH)) {
                            logger.info("sso user {} not in same path as on publish. moving author node to same path as publish", user.getID());

                            ensurePath(pathToMoveUserTo, authorizableId, session);

                            session.refresh(true);
                            session.move(user.getPath(), pathToMoveUserTo);

                            logger.info("user {} moved from {} to {}", user.getID(), user.getPath(), pathToMoveUserTo);

                        } else {
                            logger.error("non-sso user " +  user.getID() + " found at author path " + user.getPath() + " but publish path is " + pathToMoveUserTo + ". Manual update needed to resolve.");

                            //replicator.replicate(session, ReplicationActionType.DEACTIVATE, pathToMoveUserTo);
                            //replicator.replicate(session, ReplicationActionType.ACTIVATE, user.getPath());
                        }
                    }
                } else {
                    logger.info("started creating user {}", authorizableId);

                    // create user
                    String extendedIntermediatePath = CAFUtils.getRandomIntermediatePath(CAFConstants.AUTHOR_USER_SYNC_TEMP_INTERMEDIATE_PATH);
                    PrincipalImpl p = new PrincipalImpl(authorizableId);
                    user = userManager.createUser(authorizableId, UUID.createUUID(), p, extendedIntermediatePath);

                    // add email as a profile property
                    ValueFactory valueFactory = session.getValueFactory();
                    Value emailValue = valueFactory.createValue(authorizableId, PropertyType.STRING);
                    user.setProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_EMAIL, emailValue);

                    // add last modified by as a profile property
                    Value lasModifiedBy = valueFactory.createValue(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER, PropertyType.STRING);
                    user.setProperty(JcrConstants.JCR_LAST_MODIFIED_BY, lasModifiedBy);
                    user.setProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE + CAFConstants.BACKSLASH + JcrConstants.JCR_LAST_MODIFIED_BY, lasModifiedBy);

                    // add to CAF_DEFAULT group
                    // commented while resolving CAF_DEFAULT issues. CAF_DEFAULT being considered for being removed completely.
                    /*
                    Group cafDefaultGroup = (Group) userManager.getAuthorizable(CAFConstants.CAF_DEFAULT_GROUP_ID);
                    if (null != cafDefaultGroup) {
                        cafDefaultGroup.addMember(user);
                    }
                     */

                    // add to CAF_SSO_DEFAULT group if they're in the sso intermediate path
                    if (pathToMoveUserTo.contains(CAFConstants.SSO_USERS_INTERMEDIATE_PATH)) {
                        Group cafDefaultSSOGroup = (Group) userManager.getAuthorizable(CAFConstants.CAF_DEFAULT_SSO_GROUP_ID);
                        if (null != cafDefaultSSOGroup) {
                            cafDefaultSSOGroup.addMember(user);
                        }
                    }

                    logger.info("created new user {} during user sync. starting move process.", authorizableId);

                    // ensure user's new path exists
                    ensurePath(pathToMoveUserTo, authorizableId, session);


                    // execute the move of the user node
                    String oldPath = user.getPath();
                    session.refresh(true);
                    session.move(oldPath, pathToMoveUserTo);

                    logger.info("user moved from {} to {}", oldPath, pathToMoveUserTo);
                }

                session.refresh(true);
                if (session.hasPendingChanges()) {
                    session.save();
                }
            }
        } catch (RepositoryException e) {
            logger.error("error in servlet for user " + authorizableId, e);
        }

        return user;
    }

    private void ensurePath(String pathToMoveUserTo, String authorizableId, Session session) throws RepositoryException {
        // add any parts of the path beyond /home/users that do not exist
        String[] pathParts = pathToMoveUserTo.split(CAFConstants.BACKSLASH);
        String concatenatedParts = CAFConstants.HOME_USERS_PATH;

        for (int i = 3; i < pathParts.length - 1; i++) {
            String pathPart = pathParts[i];
            concatenatedParts += CAFConstants.BACKSLASH;
            concatenatedParts += pathPart;

            if (!session.nodeExists(concatenatedParts)) {
                session.refresh(true);
                Node parentNode = session.getNode(StringUtils.substringBeforeLast(concatenatedParts, CAFConstants.BACKSLASH));
                parentNode.addNode(pathPart, UserConstants.NT_REP_AUTHORIZABLE_FOLDER);

                logger.info("adding new path node {} while moving user {} during user sync", concatenatedParts, authorizableId);
            }
        }
    }

}