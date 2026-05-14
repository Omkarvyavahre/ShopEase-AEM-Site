package com.nbc.ubd.caf.core.listeners;

import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.AuthorUserReplicatedEventHandlerConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFReplicationEventGuard;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.oak.spi.security.user.UserConstants;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.distribution.event.DistributionEventTopics;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventConstants;
import org.osgi.service.event.EventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.util.Iterator;
import java.util.function.Predicate;

@Component(
        immediate = true,
        property = {
                EventConstants.EVENT_TOPIC + "=" + DistributionEventTopics.AGENT_PACKAGE_DISTRIBUTED
        }
)
public class AuthorUserReplicatedEventHandler implements EventHandler {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient AuthorUserReplicatedEventHandlerConfig authorUserReplicatedEventHandlerConfig;

    @Reference
    private transient Replicator replicator;

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private static final Predicate<String> HOME_USERS_PATHS =
            path -> path != null && path.startsWith(CAFConstants.HOME_USERS_PATH); // "/home/users"

    @Override
    public void handleEvent(final Event event) {

        // Feature is enabled when NOT disabled in config
        if (authorUserReplicatedEventHandlerConfig.isDisable_execution()) {
            logger.info("CAF Author User Replicated EventHandler is disabled via config");
            return;
        }

        // Guard handles: author-only, feature flag, external skip, topic normalization, path filtering, and ADD/activate-like check
        CAFReplicationEventGuard.EventDecision decision = CAFReplicationEventGuard.validate(
                event,
                runModesConfig,
                HOME_USERS_PATHS
        );

        if (!decision.proceed) {
            logger.debug("Skipping user replication event: {}", decision.reason);
            return;
        }

        // Process matched paths (all are under /home/users and “activate-like”)
        for (String path : decision.paths) {
            logger.debug("Executing author user replicated handler for {}", path);

            try (ResourceResolver serviceResourceResolver =
                         CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

                Session session = serviceResourceResolver.adaptTo(Session.class);
                if (session == null) {
                    logger.warn("No JCR session available for {}", path);
                    continue;
                }

                if (!session.nodeExists(path)) {
                    logger.debug("Path does not exist anymore: {}", path);
                    continue;
                }

                Node node = session.getNode(path);
                if (node == null) continue;

                if (UserConstants.NT_REP_USER.equals(node.getPrimaryNodeType().getName())) {
                    UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                    if (userManager == null) {
                        logger.warn("No UserManager available for {}", path);
                        continue;
                    }

                    Authorizable authz = userManager.getAuthorizableByPath(path);
                    if (authz instanceof User) {
                        User user = (User) authz;
                        logger.debug("User {} is being activated; recursively publishing groups", user.getID());
                        recursivelyPublishGroups(user, session);
                    } else {
                        logger.debug("Authorizable at {} is not a rep:User. Skipping.", path);
                    }
                }
            } catch (RepositoryException | ReplicationException e) {
                logger.error("Error publishing groups recursively for {}", path, e);
            }
        }
    }

    private void recursivelyPublishGroups(Authorizable userOrGroup, Session session)
            throws RepositoryException, ReplicationException {
        boolean groupsPublished = false;

        Iterator<Group> groups = userOrGroup.memberOf(); // recurses through groups tree
        while (groups.hasNext()) {
            Group group = groups.next();

            boolean skipOmitted = false;

            if (group.getID().equalsIgnoreCase(CAFConstants.CAF_DEFAULT_SSO_GROUP_ID)) {
                skipOmitted = true;
            } else {
                for (String omittedGroup : CAFUtils.groupsAlwaysOmittedFromRecursion()) {
                    if (omittedGroup.equalsIgnoreCase(group.getID())) {
                        skipOmitted = true;
                        break;
                    }
                }
            }

            if (!skipOmitted) {
                String groupPath = group.getPath();
                try {
                    session.refresh(true);
                    logger.debug("Recursively publishing group {} for {}", groupPath, userOrGroup.getID());
                    replicator.replicate(session, ReplicationActionType.ACTIVATE, groupPath);
                    groupsPublished = true;
                } catch (ReplicationException e) {
                    logger.error("Cannot replicate path {}", groupPath, e);
                }
            }
        }

    }
}
