package com.nbc.ubd.caf.core.jobs;

import com.day.cq.commons.Externalizer;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AuthorConnectionConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.oak.spi.security.user.UserConstants;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFUserSyncSender",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "User Sync Sender Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_USER_SYNC_SENDER})
public class UserSyncSenderJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient AuthorConnectionConfig authorConnectionConfig;

    @Reference
    private transient Externalizer externalizer;


    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        boolean success = false;

        if (this.runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {

            String userNodePath = job.getProperty(CAFConstants.USER_NODE_PATH, String.class);

            if (StringUtils.isEmpty(userNodePath)) {
                logger.warn("user node path not provided. Job ending.");
            } else {

                logger.trace("job started to sync profile node properties to author {}", userNodePath);

                success = sendUserNodeInfoToAuthor(userNodePath);

                logger.trace("send to author job finished {}", userNodePath);
            }

        }

        if (success) {
            return JobResult.OK;
        }
        else {
            return JobResult.CANCEL;
        }
    }

    private boolean sendUserNodeInfoToAuthor(String userNodePath) {

        logger.trace("syncing user info to author for user with path {}", userNodePath);

        AtomicBoolean success = new AtomicBoolean(false);

        // if a profile node, go back one level
        if (userNodePath.endsWith(CAFConstants.BACKSLASH + CAFConstants.PROFILE)) {
            userNodePath = userNodePath.replaceAll(CAFConstants.BACKSLASH + CAFConstants.PROFILE, "");
        }

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

            Resource userResource = serviceResourceResolver.getResource(userNodePath);
            if (null != userResource) {

                UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                assert userManager != null;
                User user = (User) userManager.getAuthorizableByPath(userNodePath);

                if (null != user) {

                    String userId = user.getID();
                    logger.trace("confirmed user with node path {} is {}", userNodePath, userId);

                    if (!CAFUtils.isCAFUser(userNodePath, userId)) {
                        logger.trace("node {} for user {} determined to not be a CAF user", userNodePath, userId);
                        return false;
                    }

                    Map<String, String> properties = new HashMap<>();

                    Node userNode = userResource.adaptTo(Node.class);
                    if (null != userNode) {

                        Node profileNode = userNode.getNode(CAFConstants.PROFILE);
                        if (null != profileNode) {

                            PropertyIterator itProperties = profileNode.getProperties();
                            SimpleDateFormat sdf = new SimpleDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT);
                            while (itProperties.hasNext()) {
                                Property property = itProperties.nextProperty();
                                String propertyName = property.getName();

                                if (!propertyName.startsWith("jcr") && !propertyName.startsWith("cq") && !propertyName.startsWith("sling")) {

                                    switch (property.getType()) {
                                        case PropertyType.DATE:
                                            Calendar date = property.getDate();
                                            if (null != date) {
                                                properties.put(PropertyType.DATE + CAFConstants.STRING_DELIMITER_LEVEL_1 + propertyName, sdf.format(date));
                                            }
                                            break;
                                        default:
                                            properties.put(property.getType() + CAFConstants.STRING_DELIMITER_LEVEL_1 + propertyName, CAFUtils.getPropertyValueAsString(property));
                                            break;
                                    }
                                }
                            }

                            // get Base64 of username/password and send as basic auth header
                            String authString = authorConnectionConfig.getAuthor_servlet_u() + CAFConstants.COLON + authorConnectionConfig.getAuthor_servlet_p();
                            String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

                            try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
                                HttpPost httpPost = new HttpPost(externalizer.authorLink(serviceResourceResolver, CAFConstants.BACKSLASH) + CAFConstants.USER_SYNC_AUTHOR_SERVLET_SUFFIX);
                                httpPost.setHeader(CAFConstants.AUTHORIZATION, CAFConstants.BASIC_WITH_SPACE + encodedString);

                                JsonObject obj = new JsonObject();
                                obj.addProperty(CAFConstants.USER_NODE_PATH, userNodePath);
                                obj.addProperty(UserConstants.REP_AUTHORIZABLE_ID, userId);

                                logger.trace("user node path is {}", userNodePath);

                                for (Map.Entry<String, String> entry : properties.entrySet()) {
                                    obj.addProperty(entry.getKey(), entry.getValue());
                                }

                                final StringEntity entity = new StringEntity(obj.toString());
                                httpPost.setEntity(entity);
                                httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                                httpPost.setHeader("Content-type", CAFConstants.APPLICATION_JSON);

                                httpClient.execute(httpPost, response -> {
                                    if (!(response.getStatusLine().getStatusCode() == HttpStatus.SC_OK)) {
                                        logger.error("error posting user sync to author for " + userId + ": " + response.getStatusLine().getReasonPhrase());
                                    } else {
                                        logger.trace("successful submission of user sync info to author for {}", userId);
                                        success.set(true);
                                    }
                                    return response;
                                });
                            } catch (IOException | RuntimeException e) {
                                logger.error("An error occurred posting to author creating a new user registration node", e);
                                success.set(false);
                            }
                        }
                    }
                }
            }
        } catch (RepositoryException e) {
            logger.error("error in job", e);
        }

        return success.get();
    }
}