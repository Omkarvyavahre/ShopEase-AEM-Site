package com.nbc.ubd.caf.core.jobs;

import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.Replicator;
import com.day.cq.search.PredicateGroup;
import com.day.cq.search.QueryBuilder;
import com.day.cq.search.result.Hit;
import com.day.cq.search.result.SearchResult;
import com.nbc.ubd.caf.core.config.GroupMembershipExpirationsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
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

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Session;
import java.util.*;

@Component(service = JobConsumer.class,
        immediate = true, name="CAF_Manual_Groups_Expiration_Consumer_Job",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Manual Groups Expiration Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_MANUAL_GROUPS_EXPIRATION})
public class ManualGroupsExpirationJobConsumer implements JobConsumer {

    @Reference
    private GroupMembershipExpirationsConfig config;

    @Reference
    private transient QueryBuilder queryBuilder;

    @Reference
    private Replicator replicator;

    @Reference
    private transient MessageGatewayService messageGatewayService;

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            logger.warn("Ignoring job {} because running this job outside of author is not supported", job.getId());
            return JobResult.CANCEL;
        }

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {
            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
            Session session = serviceResourceResolver.adaptTo(Session.class);

            if (null != userManager && null != session) {

                List<String> expiringUsers = new ArrayList<>();
                List<String> removedUsers = new ArrayList<>();
                List<String> missingDateUsers = new ArrayList<>();

                Map<String, String> predicate = new HashMap<>();
                predicate.put("path", "/home/groups");
                predicate.put("type", "rep:Authorizable");

                predicate.put("group.1_property", "rep:authorizableId");
                predicate.put("group.1_property.value", "m_%");
                predicate.put("group.1_property.operation", "like");

                predicate.put("group.2_property", "rep:authorizableId");
                predicate.put("group.2_property.value", "M_%");
                predicate.put("group.2_property.operation", "like");

                predicate.put("group.p.or", "true");

                SearchResult result = queryBuilder.createQuery(PredicateGroup.create(predicate), session).getResult();
                for (Hit hit : result.getHits()) {
                    Resource res = hit.getResource();
                    Group group = res.adaptTo(Authorizable.class) instanceof Group ? (Group) res.adaptTo(Authorizable.class) : null;
                    if (group != null) {

                        String groupId = group.getID();
                        if (groupId.toLowerCase().startsWith("m_")) {
                            Node groupNode = session.getNode(group.getPath());
                            long groupOverrideDays = 0;
                            if (groupNode.hasProperty(
                                    CAFConstants.PROFILE
                                            + CAFConstants.BACKSLASH
                                            + CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS
                            )) {
                                groupOverrideDays = groupNode.getProperty(
                                        CAFConstants.PROFILE
                                                + CAFConstants.BACKSLASH
                                                + CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS
                                ).getLong();
                            }
                            if (groupOverrideDays == 0) {
                                groupOverrideDays = config.getExpiration_days();
                            }

                            Calendar now = Calendar.getInstance();
                            Calendar threshold = Calendar.getInstance();
                            threshold.add(Calendar.DAY_OF_YEAR, config.getWarning_days());

                            boolean anyChanges = false;

                            Iterator<Authorizable> members = group.getMembers();
                            while (members.hasNext()) {
                                Authorizable user = members.next();
                                if (user.isGroup()) continue;

                                String userId = user.getID();
                                Node userNode = session.getNode(user.getPath());
                                Node profileNode = userNode.getNode(CAFConstants.PROFILE);

                                boolean found = false;
                                if (profileNode.hasNode(CAFConstants.NODENAME_GROUPS_EXPIRATION)) {
                                    Node overrides = profileNode.getNode(CAFConstants.NODENAME_GROUPS_EXPIRATION);
                                    if (null != overrides) {
                                        for (NodeIterator it = overrides.getNodes(); it.hasNext(); ) {
                                            Node override = (Node) it.next();
                                            if (!override.hasProperty(CAFConstants.CAF_PROPERTY_GROUPID) || !groupId.equals(override.getProperty(CAFConstants.CAF_PROPERTY_GROUPID).getString()))
                                                continue;
                                            found = true;

                                            Calendar dateAdded = override.hasProperty(CAFConstants.CAF_PROPERTY_DATEADDED) ? override.getProperty(CAFConstants.CAF_PROPERTY_DATEADDED).getDate() : null;
                                            long overrideDays = override.hasProperty(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS) ? override.getProperty(CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS).getLong() : groupOverrideDays;

                                            if (dateAdded == null) {
                                                missingDateUsers.add(userId + " in group " + groupId);
                                                break;
                                            }

                                            Calendar expirationDate = (Calendar) dateAdded.clone();
                                            expirationDate.add(Calendar.DAY_OF_YEAR, (int) overrideDays);

                                            if (expirationDate.before(now)) {
                                                if (config.isDo_removals()) {
                                                    group.removeMember(user);
                                                    override.remove();
                                                    serviceResourceResolver.commit();
                                                    replicator.replicate(session, ReplicationActionType.ACTIVATE, user.getPath());

                                                    String msg = userId + " removed from group " + groupId + " (expired on " + expirationDate.getTime() + ")";
                                                    removedUsers.add(msg);
                                                    logger.info(msg);

                                                    anyChanges = true;
                                                }
                                                else {
                                                    String msg = "Automatic removal is disabled. If enabled, " + userId + " would have been removed from group " + groupId + " (expired on " + expirationDate.getTime() + ")";
                                                    removedUsers.add(msg);
                                                    logger.info(msg);
                                                }

                                            } else if (expirationDate.before(threshold)) {
                                                long daysLeft = (expirationDate.getTimeInMillis() - now.getTimeInMillis()) / (1000 * 60 * 60 * 24);
                                                String msg = userId + " in group " + groupId + " expires in " + daysLeft + " days (" + expirationDate.getTime() + ")";
                                                expiringUsers.add(msg);
                                                logger.info(msg);
                                            }
                                            break;
                                        }
                                    }
                                }

                                if (!found) {
                                    // User is a member but no override entry for this group
                                    // create the group membership node for the user and set caf:date-added as today
                                    CAFUtils.UserAndGroupUtils.AddManualGroupExpirationNodesForUser(false, user.getPath(), groupId, Calendar.getInstance(), serviceResourceResolver);
                                    missingDateUsers.add(userId + " in group " + groupId);
                                    logger.info("{} did not have a date added value on their user profile for group {}. Added as today {}", userId, groupId, Calendar.getInstance());
                                }
                            }

                            if (anyChanges) {
                                serviceResourceResolver.commit();
                                replicator.replicate(session, ReplicationActionType.ACTIVATE, group.getPath());
                            }
                        }
                    }
                }

                StringBuilder body = new StringBuilder();
                if (!expiringUsers.isEmpty() || !removedUsers.isEmpty() || !missingDateUsers.isEmpty()) {
                    if (!expiringUsers.isEmpty()) {
                        body.append("<p><strong>Users expiring soon:</strong><br />");
                        body.append("-----------------------------------------------<br />");
                        expiringUsers.forEach(e -> body.append("- ").append(e).append("<br />"));
                        body.append("</p>");
                    }
                    if (!removedUsers.isEmpty()) {
                        body.append("<p><strong>Users removed due to expiration:</strong><br />");
                        body.append("-----------------------------------------------<br />");
                        removedUsers.forEach(e -> body.append("- ").append(e).append("<br />"));
                        body.append("</p>");
                    }
                    if (!missingDateUsers.isEmpty()) {
                        body.append("<p><strong>Users missing 'added to group' date (").append(Calendar.getInstance().toString()).append(" has been added):</strong><br />");
                        body.append("-----------------------------------------------<br />");
                        missingDateUsers.forEach(e -> body.append("- ").append(e).append("<br />"));
                        body.append("</p>");
                    }
                }

                HashSet<String> toAddresses = new HashSet<>();
                toAddresses.add(config.getEmail_address());

                String subject = "CAF "
                        + (this.runModesConfig.getRunModes().contains(CAFConstants.PROD) ? CAFConstants.PROD : CAFConstants.NON_PROD).toUpperCase()
                        + " Manual Groups Job: " + removedUsers.size() + " removed, " + expiringUsers.size() + " expiring, " + missingDateUsers.size() + " no added date";
                sendEmail(toAddresses, subject, body.toString());
            }
        } catch (Exception e) {
            logger.error("CAF group expiration job failed", e);
            return JobResult.CANCEL;
        }

        return JobResult.OK;
    }

    private void sendEmail(HashSet<String> toAddresses, String subject, String bodyText) {

        if (toAddresses.isEmpty()) {
            return;
        }

        try {
            HtmlEmail email = new HtmlEmail();
            email.setSubject(subject);

            StringBuilder htmlHeader = CAFUtils.getEmailHeader();

            email.addTo(toAddresses.toArray(new String[0]));

            String emailBody = htmlHeader + bodyText +  "</body></html>";
            email.setMsg(emailBody);

            MessageGateway<HtmlEmail> messageGateway;
            messageGateway = messageGatewayService.getGateway(HtmlEmail.class);
            messageGateway.send(email);

        } catch (EmailException e) {
            logger.error("email error", e);
        }
    }
}
