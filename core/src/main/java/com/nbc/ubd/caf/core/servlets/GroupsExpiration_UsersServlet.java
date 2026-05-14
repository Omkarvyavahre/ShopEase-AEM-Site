package com.nbc.ubd.caf.core.servlets;

import com.adobe.granite.ui.components.ds.DataSource;
import com.adobe.granite.ui.components.ds.EmptyDataSource;
import com.adobe.granite.ui.components.ds.SimpleDataSource;
import com.adobe.granite.ui.components.ds.ValueMapResource;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.GroupMembershipExpirationsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.jackrabbit.JcrConstants;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceMetadata;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.api.wrappers.ValueMapDecorator;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.servlet.Servlet;
import java.io.IOException;
import java.util.*;

@Component( service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to retrieve user group expirations" })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/user-groups-expiration", methods = HttpConstants.METHOD_GET)
public class GroupsExpiration_UsersServlet extends SlingSafeMethodsServlet {

    private static final long serialVersionUID = 1L;

    @Reference
    private transient GroupMembershipExpirationsConfig groupMembershipExpirationsConfig;

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient Replicator replicator;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) throws IOException {

        if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            ResourceResolver resolver = request.getResourceResolver();
            List<Resource> groupResources = new ArrayList<>();

            boolean changesMade = false;

            request.setAttribute(DataSource.class.getName(), EmptyDataSource.instance());

            String userPath = request.getRequestPathInfo().getSuffix(); // Expect suffix like /home/users/a/admin
            if (userPath == null || userPath.isEmpty()) {
                response.setStatus(SlingHttpServletResponse.SC_BAD_REQUEST);
                return;
            }

            String overridesPath = userPath
                    + CAFConstants.BACKSLASH
                    + CAFConstants.PROFILE_GROUPS_EXPIRATION_NODE;

            int itemIndex = 0;

            try {
                UserManager userManager = resolver.adaptTo(UserManager.class);
                Authorizable authorizable = userManager != null ? userManager.getAuthorizableByPath(userPath) : null;

                if (authorizable != null && !authorizable.isGroup()) {

                    // get any settings already on the user's profile node
                    List<Map<String, Object>> editedGroups = new ArrayList<>();
                    Resource parentNodeOnProfile = resolver.getResource(overridesPath);

                    if (parentNodeOnProfile != null) {
                        for (Resource item : parentNodeOnProfile.getChildren()) {
                            ValueMap props = item.getValueMap();

                            String groupId = props.get(CAFConstants.CAF_PROPERTY_GROUPID, "");
                            Calendar dateAdded = props.get(CAFConstants.CAF_PROPERTY_DATEADDED, Calendar.class);
                            Integer days = props.get(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS, 0);

                            if (!groupId.isEmpty()) {
                                Map<String, Object> vm = new HashMap<>();
                                vm.put(CAFConstants.CAF_PROPERTY_GROUPID, groupId);
                                vm.put(CAFConstants.CAF_PROPERTY_DATEADDED, dateAdded);
                                vm.put(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS, days);
                                editedGroups.add(vm);
                            }
                        }
                        itemIndex = editedGroups.size();
                    }

                    // get all the m_groups the user is a part of
                    Set<String> currentGroupIds = new HashSet<>();
                    Iterator<Group> groupIterator = authorizable.memberOf();
                    while (groupIterator.hasNext()) {
                        Group group = groupIterator.next();
                        String groupId = group.getID();

                        if (groupId.toLowerCase().startsWith("m_")) {

                            currentGroupIds.add(groupId);

                            // default values
                            Integer days = 0;
                            Calendar dateAdded = Calendar.getInstance(); // current datetime

                            boolean alreadyExists = false;

                            // check if override already exists
                            for (Map<String, Object> editedMap : editedGroups) {
                                if ((editedMap.get(CAFConstants.CAF_PROPERTY_GROUPID)).equals(groupId)) {
                                    days = (Integer) editedMap.get(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS);
                                    dateAdded = (Calendar) editedMap.get(CAFConstants.CAF_PROPERTY_DATEADDED);
                                    alreadyExists = true;
                                    break;
                                }
                            }

                            // If not found, persist a new override node
                            if (!alreadyExists) {
                                CAFUtils.UserAndGroupUtils.AddManualGroupExpirationNodesForUser(false, userPath, groupId, dateAdded, itemIndex, resolver);
                            }

                            // Always return the group in the response
                            ValueMap vm = new ValueMapDecorator(new HashMap<>());
                            vm.put(CAFConstants.CAF_PROPERTY_GROUPID, groupId);
                            vm.put(CAFConstants.CAF_PROPERTY_DATEADDED, dateAdded);
                            vm.put(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS, days);

                            groupResources.add(new ValueMapResource(
                                    resolver,
                                    new ResourceMetadata(),
                                    JcrConstants.NT_UNSTRUCTURED,
                                    new ValueMapDecorator(vm)
                            ));
                        }
                    }

                    // Remove stale override nodes
                    if (parentNodeOnProfile != null) {
                        boolean changesMadeDelete = false;

                        for (Resource child : parentNodeOnProfile.getChildren()) {
                            Node childNode = child.adaptTo(javax.jcr.Node.class);
                            if (childNode != null) {
                                if (childNode.hasProperty(CAFConstants.CAF_PROPERTY_GROUPID)) {
                                    if (!currentGroupIds.contains(childNode.getProperty(CAFConstants.CAF_PROPERTY_GROUPID).getString())) {
                                        // remove from publish
                                        String stalePath = childNode.getPath();
                                        try {
                                            replicator.replicate(resolver.adaptTo(Session.class), ReplicationActionType.DEACTIVATE, stalePath);
                                        } catch (Exception e) {
                                            logger.warn("Failed to deactivate stale override node: {}", stalePath, e);
                                        }

                                        // remove from author
                                        childNode.remove();

                                        changesMadeDelete = true;
                                    }
                                }
                            }
                        }

                        if (changesMadeDelete) {
                            changesMade = true;
                        }
                    }
                }

                if (changesMade) {
                    resolver.commit();

                    Session session = resolver.adaptTo(Session.class);
                    if (session != null) {
                        try {
                            replicator.replicate(session, ReplicationActionType.ACTIVATE, overridesPath);
                        } catch (Exception e) {
                            logger.error("Replication failed for: {}", userPath, e);
                        }
                    }
                }

                DataSource ds = new SimpleDataSource(groupResources.iterator());
                request.setAttribute(DataSource.class.getName(), ds);

            } catch (RepositoryException e) {
                throw new IOException("Failed to read user profile expiration overrides", e);
            }
        }
    }
}
