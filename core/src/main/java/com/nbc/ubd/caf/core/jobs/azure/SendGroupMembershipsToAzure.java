package com.nbc.ubd.caf.core.jobs.azure;

import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.EncryptionConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.time.Instant;
import java.util.*;

@Component(service = JobConsumer.class,
        immediate = true, name="CAF_Send_Group_Memberships_To_Azure_Consumer_Job",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Send Group Memberships To Azure Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_UPDATE_UG_IN_AZURE})
public class SendGroupMembershipsToAzure implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient EncryptionConfig encryptionConfig;

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Reference
    private transient RunModesConfig runModesConfig;

    @Override
    public JobResult process(Job job) {

        if (runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {
            return JobResult.CANCEL;
        }

        if (!azureFunctionsConfig.isAzure_upload_ug_enabled()) {
            logger.warn("Azure upload UG is not enabled via CM var. Skipping job {}", job.getId());
            return JobResult.CANCEL;
        }

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

            Session session = serviceResourceResolver.adaptTo(Session.class);
            assert session != null;

            List<Map<String, Object>> users = new ArrayList<>();
            List<Map<String, String>> groups = new ArrayList<>();

            collectUsersAndGroups(serviceResourceResolver, users, groups);

            Map<String, Object> exportJson = new HashMap<>();
            exportJson.put("timestamp", Instant.now().toString());
            exportJson.put("users", users);
            exportJson.put("groups", groups);

            String uri = azureFunctionsConfig.getAzure_upload_ug_uri();
            CAFUtils.sendJsonAsFileToAzureFunction(exportJson, "aem_ug.json.gz", uri, azureFunctionsConfig);

        }

        return JobResult.OK;
    }


    private void collectUsersAndGroups(ResourceResolver resolver,
                                       List<Map<String, Object>> users,
                                       List<Map<String, String>> groups) {
        try {
            // Walk groups
            Resource groupsRoot = resolver.getResource("/home/groups");
            if (groupsRoot != null) {
                for (Resource child : groupsRoot.getChildren()) {
                    collectGroupsRecursive(child, groups);
                }
            }

            // Walk users
            Resource usersRoot = resolver.getResource("/home/users");
            if (usersRoot != null) {
                for (Resource child : usersRoot.getChildren()) {
                    collectUsersRecursive(child, users);
                }
            }
        } catch (Exception e) {
            logger.error("Error walking user repository", e);
        }
    }

    private void collectGroupsRecursive(Resource res, List<Map<String, String>> groups) {
        ValueMap vm = res.getValueMap();

        if ("rep:Group".equals(vm.get("jcr:primaryType", String.class))) {
            Map<String, String> groupMap = new HashMap<>();
            groupMap.put("id", res.getName());

            String displayName = vm.get("profile/givenName", res.getName());
            groupMap.put("displayName", displayName);

            groups.add(groupMap);
        }

        for (Resource child : res.getChildren()) {
            collectGroupsRecursive(child, groups);
        }
    }

    private void collectUsersRecursive(Resource res,
                                       List<Map<String, Object>> users) throws RepositoryException {
        ValueMap vm = res.getValueMap();

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
            if ("rep:User".equals(vm.get("jcr:primaryType", String.class))) {
                String principalName = res.getName();

                String userStatus = vm.containsKey("userStatus") ? "enabled" : "disabled";

                Resource profileRes = serviceResourceResolver.getResource(res.getPath() + "/profile");
                if (profileRes != null) {
                    Node profileNode = profileRes.adaptTo(Node.class);
                    if (profileNode != null && profileNode.hasProperty("email")) {
                        try {
                            String email = profileNode.getProperty("email").getString();

                            if (email != null && !email.trim().isEmpty()) {
                                Map<String, Object> userMap = new HashMap<>();
                                userMap.put("principleName", principalName);
                                userMap.put("userStatus", userStatus);
                                userMap.put("global_data_u",
                                        CAFUtils.EncryptionUtil.hashWithSHA256(principalName, encryptionConfig));
                                userMap.put("email", email);

                                // Call putIfExists with Node (not ValueMap)
                                putIfExists(profileNode, "environment", userMap);
                                putIfExists(profileNode, "companyName", userMap);
                                putIfExists(profileNode, "contractNumber", userMap);
                                putIfExists(profileNode, "country", userMap);
                                putIfExists(profileNode, "familyName", userMap);
                                putIfExists(profileNode, "givenName", userMap);
                                putIfExists(profileNode, "jobRole", userMap);
                                putIfExists(profileNode, "site", userMap);
                                putIfExists(profileNode, "caf:lastActivityTime", userMap);

                                // Group memberships via UserManager
                                UserManager um = serviceResourceResolver.adaptTo(UserManager.class);
                                if (um != null) {
                                    Authorizable auth = um.getAuthorizable(principalName);
                                    if (auth instanceof User) {
                                        List<String> groupIds = new ArrayList<>();
                                        Iterator<Group> memberships = ((User) auth).memberOf();
                                        while (memberships.hasNext()) {
                                            groupIds.add(memberships.next().getID());
                                        }
                                        userMap.put("userGroups", groupIds);
                                    }
                                }

                                users.add(userMap);
                            }
                        } catch (RepositoryException e) {
                            logger.warn("Could not read profile/email for user {}", principalName, e);
                        }
                    }
                }
            }
        }

        for (Resource child : res.getChildren()) {
            collectUsersRecursive(child, users);
        }
    }

    private void putIfExists(Node node, String propertyName, Map<String, Object> map) throws RepositoryException {
        if (node.hasProperty(propertyName)) {
            if (node.getProperty(propertyName).isMultiple()) {
                Value[] values = node.getProperty(propertyName).getValues();
                List<String> list = new ArrayList<>();
                for (Value v : values) {
                    list.add(v.getString());
                }
                map.put(propertyName, list);
            } else {
                map.put(propertyName, node.getProperty(propertyName).getString());
            }
        }
    }

}