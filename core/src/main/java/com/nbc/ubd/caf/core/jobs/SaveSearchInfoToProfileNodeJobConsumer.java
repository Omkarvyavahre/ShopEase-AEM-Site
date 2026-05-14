package com.nbc.ubd.caf.core.jobs;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;
import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFSaveSearchInfoToProfileNode",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "Save Search Info to Profile Node Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_SAVE_SEARCH_INFO_TO_PROFILE_NODE})
public class SaveSearchInfoToProfileNodeJobConsumer implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        String userPath = job.getProperty(CAFConstants.USER_NODE_PATH, String.class);
        String userId = job.getProperty(CAFConstants.USER_ID, String.class);
        String serializedSearchPathsOnProfileNode = job.getProperty(CAFConstants.SEARCH_PATHS, String.class);
        String serializedExcludedPathsOnProfileNode = job.getProperty(CAFConstants.EXCLUDED_PATHS, String.class);
        String serializedSearchRsgIdsOnProfileNode = job.getProperty(CAFConstants.RSG_IDS, String.class);

        Type setType = new TypeToken<HashSet<String>>() {
        }.getType();

        HashSet<String> searchPathsOnProfileNode = null;
        HashSet<String> excludedPathsOnProfileNode = null;
        HashSet<String> searchRsgIdsOnProfileNode = null;

        if (null != serializedSearchPathsOnProfileNode) {
            searchPathsOnProfileNode = new Gson().fromJson(serializedSearchPathsOnProfileNode, setType);
        }

        if (null != serializedExcludedPathsOnProfileNode) {
            excludedPathsOnProfileNode = new Gson().fromJson(serializedExcludedPathsOnProfileNode, setType);
        }

        if (null != serializedSearchRsgIdsOnProfileNode) {
            searchRsgIdsOnProfileNode = new Gson().fromJson(serializedSearchRsgIdsOnProfileNode, setType);
        }

        if (!StringUtils.isEmpty(userId) && !StringUtils.isEmpty(userPath)) {

            saveGroupMembershipsToProfile(userId, userPath, searchPathsOnProfileNode, excludedPathsOnProfileNode, searchRsgIdsOnProfileNode);
        }

        return JobResult.OK;
    }

    private void saveGroupMembershipsToProfile(String userId, String userPath, HashSet<String> searchPathsOnProfileNode, HashSet<String> excludedPathsOnProfileNode, HashSet<String> searchRsgIdsOnProfileNode) {

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {
            logger.debug("started saving query info user node profile node for {}", userId);

            SimpleDateFormat sdf = new SimpleDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT);

            Session serviceSession = serviceResourceResolver.adaptTo(Session.class);
            if (null != serviceSession) {
                Node userProfileNode = serviceSession.getNode(userPath + CAFConstants.BACKSLASH + CAFConstants.PROFILE);
                if (null != userProfileNode) {

                    String[] values = CAFUtils.hashSetToStringArray(searchPathsOnProfileNode);
                    CAFUtils.setPropertyOnStringArrayProperty(userProfileNode, CAFConstants.SAVED_SEARCH_ALLOWED_PATHS, values);

                    values = CAFUtils.hashSetToStringArray(excludedPathsOnProfileNode);
                    CAFUtils.setPropertyOnStringArrayProperty(userProfileNode, CAFConstants.SAVED_SEARCH_EXCLUDED_PATHS, values);

                    values = CAFUtils.hashSetToStringArray(searchRsgIdsOnProfileNode);
                    CAFUtils.setPropertyOnStringArrayProperty(userProfileNode, CAFConstants.SAVED_SEARCH_RSGIDS, values);

                    Value dt = serviceSession.getValueFactory().createValue(sdf.format(new Date()));
                    userProfileNode.setProperty(CAFConstants.SAVED_SEARCH_LASTSAVEDQUERYDATE, dt);

                    // add last modified by as a profile property
                    CAFUtils.addLastModifiedBy(serviceSession, userProfileNode);

                    serviceSession.refresh(true);
                    serviceSession.save();
                }
            }
            logger.debug("finished saving query info user node profile node for {}", userId);
        } catch (RepositoryException e) {
            logger.warn("could not save user node for " + userId, e);
        }
    }
}