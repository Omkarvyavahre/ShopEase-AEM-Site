package com.nbc.ubd.caf.core.listeners;

import com.nbc.ubd.caf.core.config.GroupMembershipExpirationsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.jackrabbit.JcrConstants;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;

@Component(
        service = ResourceChangeListener.class,
        immediate = true,
        property = {
                ResourceChangeListener.PATHS + "=/home/groups",
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_ADDED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_CHANGED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_PROVIDER_ADDED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_PROVIDER_REMOVED
        }
)
public class GroupMembershipChangeListener implements ResourceChangeListener {

    private static final Logger log = LoggerFactory.getLogger(GroupMembershipChangeListener.class);

    @Reference
    private transient GroupMembershipExpirationsConfig groupMembershipExpirationsConfig;

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private ResourceResolverFactory resolverFactory;

    @Override
    public void onChange(List<ResourceChange> changes) {
        if (!runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) return;

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

            for (ResourceChange change : changes) {
                String groupPath = change.getPath();

                Resource groupRes = serviceResourceResolver.getResource(groupPath);
                if (groupRes == null) continue;

                assert userManager != null;
                Authorizable authorizable = userManager.getAuthorizableByPath(groupRes.getPath());
                if (!(authorizable instanceof Group)) continue;

                Group group = (Group) authorizable;
                String groupId = group.getID();
                if (!groupId.toLowerCase().startsWith("m_")) continue;

                // Determine expirationDays (override > group default > config default)
                int expirationDays = groupMembershipExpirationsConfig.getExpiration_days();
                ValueMap vm = groupRes.getValueMap();
                if (vm.containsKey(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS)) {
                    expirationDays = vm.get(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS, expirationDays);
                }

                Iterator<Authorizable> members = group.getMembers();
                while (members.hasNext()) {
                    Authorizable member = members.next();
                    if (member.isGroup()) continue;

                    String userPath = member.getPath();
                    Resource profileResource = serviceResourceResolver.getResource(userPath + "/profile");
                    if (profileResource == null) continue;

                    Node profileNode = profileResource.adaptTo(Node.class);
                    if (profileNode == null) continue;

                    Node overridesNode = profileNode.hasNode(CAFConstants.NODENAME_GROUPS_EXPIRATION)
                            ? profileNode.getNode(CAFConstants.NODENAME_GROUPS_EXPIRATION)
                            : profileNode.addNode(CAFConstants.NODENAME_GROUPS_EXPIRATION, JcrConstants.NT_UNSTRUCTURED);

                    String itemNodeName = null;
                    int itemIndex = 0;
                    boolean hasGroupOnUserNodeAlready = false;
                    if (overridesNode.hasNodes()) {
                        NodeIterator childNodes = overridesNode.getNodes();
                        while (childNodes.hasNext()) {
                            Node groupNodeOnUser = childNodes.nextNode();
                            if (groupNodeOnUser.hasProperty(CAFConstants.CAF_PROPERTY_GROUPID)) {
                                if (groupId.equals(groupNodeOnUser.getProperty(CAFConstants.CAF_PROPERTY_GROUPID).getString())) {
                                    hasGroupOnUserNodeAlready = true;
                                    itemNodeName = groupNodeOnUser.getName();
                                    break;
                                }
                            }
                            itemIndex++;
                        }
                    }

                    if (!hasGroupOnUserNodeAlready) {
                        // determine the item name
                        itemNodeName = "item" + itemIndex;
                        Node newOverride = overridesNode.addNode(itemNodeName, JcrConstants.NT_UNSTRUCTURED);
                        newOverride.setProperty(CAFConstants.CAF_PROPERTY_GROUPID, groupId);
                        newOverride.setProperty(CAFConstants.CAF_PROPERTY_DATEADDED, Calendar.getInstance());

                        log.info("Added override for group {} to user {}", groupId, member.getID());
                        profileNode.getSession().save();
                    }
                }
            }

        } catch (RepositoryException e) {
            log.error("Failed to process group membership change", e);
        }
    }
}
