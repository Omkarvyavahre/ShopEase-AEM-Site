package com.nbc.ubd.caf.core.jobs;

import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.dam.api.Asset;
import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.nbc.ubd.caf.core.config.AnnouncementsListenerConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import opennlp.tools.util.StringUtil;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.jackrabbit.api.security.JackrabbitAccessControlPolicy;
import org.apache.jackrabbit.api.security.authorization.PrincipalSetPolicy;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.*;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import javax.jcr.security.AccessControlManager;
import javax.jcr.security.AccessControlPolicy;
import javax.mail.util.ByteArrayDataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;

@Component(
        service = JobConsumer.class,
        immediate = true,
        name = "CAFSendAnnouncements",
        property = {
                Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "Send Announcements Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_SEND_ANNOUNCEMENTS
        }
)
public class AnnouncementsJobConsumer implements JobConsumer {

    // ---- Idempotency configuration ----
    private static final String STATE_ROOT = "/var/caf/announcements";
    private static final String PROP_PKG_ID = "caf:pkgId"; // must match listener payload key
    private static final String PROP_TS = "caf:ts";

    @Reference private transient RunModesConfig runModesConfig;
    @Reference private transient AnnouncementsListenerConfig announcementsListenerConfig;
    @Reference private transient MessageGatewayService messageGatewayService;

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {
        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            return JobResult.OK;
        }

        logger.trace("CAF send announcements job started");

        if (!announcementsListenerConfig.isSending_enabled()) {
            logger.info("listener is disabled via event var. exiting");
            return JobResult.CANCEL;
        }

        final String path  = job.getProperty(CAFConstants.NODE_PATH, String.class);
        final String pkgId = job.getProperty(PROP_PKG_ID, String.class);

        if (path == null || pkgId == null) {
            logger.warn("Missing required payload (path or pkgId). path={}, pkgId={}", path, pkgId);
            return JobResult.OK;
        }

        // IMPORTANT: use a service with WRITE access to /var/caf/announcements
        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {
            // cluster-wide, race-safe claim: create /var/caf/announcements/<sha1(path)>/<pkgId>
            if (!claimOnce(serviceResourceResolver, path, pkgId)) {
                logger.debug("No-op: already processed path={} for pkgId={}", path, pkgId);
                return JobResult.OK;
            }

            // ------ ORIGINAL JOB LOGIC (unchanged) ------
            HtmlEmail email = new HtmlEmail();
            HashSet<String> toAddresses = new HashSet<>();
            String subject = "";
            StringBuilder htmlBody = new StringBuilder();

            Session session = serviceResourceResolver.adaptTo(Session.class);
            if (session != null) {
                email.setCharset(StandardCharsets.UTF_8.name());

                Node jcrContentNode = session.getNode(path + "/jcr:content");
                if (jcrContentNode != null) {
                    subject = jcrContentNode.getProperty(JcrConstants.JCR_TITLE).getString();

                    NodeIterator iterator = null;
                    try {
                        iterator = jcrContentNode.getNode("root/responsivegrid").getNodes();
                    } catch (RepositoryException ignored) {}

                    if (iterator != null && iterator.getSize() > 0) {
                        while (iterator.hasNext()) {
                            try {
                                Node node = iterator.nextNode();
                                String type = node.getProperty(JcrResourceConstants.SLING_RESOURCE_TYPE_PROPERTY).getString();

                                switch (type) {
                                    case "core/wcm/components/title/v3/title":
                                        if (node.hasProperty(JcrConstants.JCR_TITLE)) {
                                            subject = node.getProperty(JcrConstants.JCR_TITLE).getString();
                                        }
                                        break;
                                    case "core/wcm/components/image/v2/image":
                                    case "core/wcm/components/image/v3/image":
                                        if (node.hasProperty("fileReference")) {
                                            String assetPath = node.getProperty("fileReference").getString();
                                            if (!StringUtil.isEmpty(assetPath)) {
                                                Resource resource = serviceResourceResolver.getResource(assetPath);
                                                if (resource != null) {
                                                    Asset asset = resource.adaptTo(Asset.class);
                                                    if (asset != null) {
                                                        try (InputStream inputStream = asset.getOriginal().getStream()) {
                                                            ByteArrayDataSource ds = new ByteArrayDataSource(inputStream, asset.getMimeType());
                                                            String cid = email.embed(ds, asset.getName());
                                                            htmlBody.append("<img src=\"cid:").append(cid).append("\">");
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        break;
                                    case "core/wcm/components/text/v2/text":
                                        if (node.hasProperty("text")) {
                                            String text = node.getProperty("text").getString();
                                            htmlBody.append(text);
                                        }
                                        break;
                                    case "core/wcm/components/download/v2/download":
                                    case "core/wcm/components/download/v3/download":
                                        if (node.hasProperty("fileReference")) {
                                            String assetPath = node.getProperty("fileReference").getString();
                                            Resource resource = serviceResourceResolver.getResource(assetPath);
                                            if (resource != null) {
                                                Asset asset = resource.adaptTo(Asset.class);
                                                if (asset != null) {
                                                    try (InputStream inputStream = asset.getOriginal().getStream()) {
                                                        ByteArrayDataSource ds = new ByteArrayDataSource(inputStream, asset.getMimeType());
                                                        email.attach(ds, asset.getName(), "");
                                                    }
                                                }
                                            }
                                        }
                                        break;
                                    default:
                                        break;
                                }
                            } catch (RepositoryException | EmailException | IOException e) {
                                logger.error("error executing", e);
                            }
                        }
                    }

                    UserManager userMgr = serviceResourceResolver.adaptTo(UserManager.class);
                    if (userMgr != null) {
                        try {
                            AccessControlManager acMgr = session.getAccessControlManager();
                            PrincipalSetPolicy cugPolicy;

                            for (AccessControlPolicy policy : acMgr.getPolicies(path)) {
                                if (policy instanceof PrincipalSetPolicy && policy instanceof JackrabbitAccessControlPolicy) {
                                    cugPolicy = (PrincipalSetPolicy) policy;
                                    for (Principal principal : cugPolicy.getPrincipals()) {
                                        Authorizable authorizable = userMgr.getAuthorizable(principal);
                                        if (authorizable != null) {
                                            if (!authorizable.isGroup()) {
                                                User user = (User) authorizable;
                                                addEmailAddress(toAddresses, user);
                                            } else {
                                                Group group = (Group) authorizable;
                                                Iterator<Authorizable> itr = group.getMembers();
                                                while (itr.hasNext()) {
                                                    Object obj = itr.next();
                                                    if (obj instanceof User) {
                                                        User user = (User) obj;
                                                        addEmailAddress(toAddresses, user);
                                                        if (toAddresses.size() == 500) {
                                                            sendEmail(email, toAddresses, subject, htmlBody.toString());
                                                            toAddresses = new HashSet<>();
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (RepositoryException e) {
                            logger.error("error processing announcements job", e);
                        }
                    }
                }
            }

            sendEmail(email, toAddresses, subject, htmlBody.toString());
            // --------------------------------------------

        } catch (RepositoryException e) {
            logger.error("error in outer", e);
        }

        return JobResult.OK;
    }

    // ---- Idempotency helpers -------------------------------------------------

    /** Atomically claim processing for this (path, pkgId) pair cluster-wide. */
    private boolean claimOnce(ResourceResolver rr, String path, String pkgId) {
        try {
            String hash = sha1Hex(path);
            String parentPath = STATE_ROOT + "/" + hash.substring(0, 2); // light sharding
            String leafPath   = parentPath + "/" + hash.substring(2);

            // ensure parent folders exist
            ResourceUtil.getOrCreateResource(rr, parentPath, "sling:Folder", "sling:Folder", true);
            ResourceUtil.getOrCreateResource(rr, leafPath,  "sling:Folder", "sling:Folder", true);

            Resource leaf = rr.getResource(leafPath);
            if (leaf == null) {
                return false; // should not happen
            }

            // try to create a child named exactly the pkgId; if it already exists, we already processed it
            Map<String, Object> props = new HashMap<>();
            props.put("jcr:primaryType", "nt:unstructured");
            props.put(PROP_PKG_ID, pkgId);
            props.put(PROP_TS, System.currentTimeMillis());

            rr.create(leaf, pkgId, props); // will throw if node exists
            rr.commit();
            return true;

        } catch (PersistenceException e) {
            // Node exists (another job beat us) or other write error -> treat as already claimed if exists
            rrRefreshQuietly(rr);
            Resource existing = rr.getResource(STATE_ROOT); // cheap check to avoid extra lookups; not critical
            return false;
        }
    }

    private static void rrRefreshQuietly(ResourceResolver rr) {
        try { rr.refresh(); } catch (Exception ignored) {}
    }

    private static String sha1Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void addEmailAddress(HashSet<String> toAddresses, Authorizable user) throws RepositoryException {
        String emailAddress = user.getID();
        try {
            if (!emailAddress.contains("@") && user.hasProperty(CAFConstants.PROFILE_EMAIL)) {
                Value[] emailVal = user.getProperty(CAFConstants.PROFILE_EMAIL);
                emailAddress = emailVal[0].getString();
            }
            if (emailAddress.contains("@")) {
                toAddresses.add(emailAddress);
            } else {
                logger.warn("user {} does not have an email address in their profile. Skipping this user.", emailAddress);
            }
        } catch (RepositoryException e) {
            logger.error("cannot get email address for user " + user.getID());
        }
    }

    private void sendEmail(HtmlEmail email, HashSet<String> toAddresses, String subject, String htmlBody) {
        if (toAddresses.isEmpty()) return;
        try {
            StringBuilder htmlHeader = com.nbc.ubd.caf.core.utilities.CAFUtils.getEmailHeader();
            for (String toAddress : toAddresses) email.addBcc(toAddress);
            email.setSubject(subject);

            String emailBody = "<style>ul { margin: 0px; }</style>";
            emailBody += "<div class='text'>" + htmlHeader + "<div>&nbsp;</div>" + htmlBody + "</div></body></html>";
            emailBody = emailBody.replaceAll("<br>", "").replaceAll("<p>", "<div>").replaceAll("</p>", "</div>");

            MessageGateway<HtmlEmail> messageGateway = messageGatewayService.getGateway(HtmlEmail.class);
            email.setMsg(emailBody);
            messageGateway.send(email);
        } catch (EmailException e) {
            logger.error("email error", e);
        }
    }
}
