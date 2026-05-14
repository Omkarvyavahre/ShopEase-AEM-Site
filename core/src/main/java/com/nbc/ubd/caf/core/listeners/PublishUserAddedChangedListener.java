package com.nbc.ubd.caf.core.listeners;

import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.config.OAuthProviderSettingsConfig;
import com.nbc.ubd.caf.core.config.PublishUserAddedChangedListenerConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.*;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.apache.sling.event.jobs.JobManager;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.propertytypes.ServiceDescription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component(service = ResourceChangeListener.class,
        immediate = true,
        property = {
                ResourceChangeListener.PATHS + "=" + CAFConstants.HOME_USERS_PATH,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_ADDED,
                ResourceChangeListener.CHANGES + "=" + ResourceChangeListener.CHANGE_CHANGED
        }
)
@ServiceDescription("listen on additions of CAF external users")
public class PublishUserAddedChangedListener implements ResourceChangeListener {

    @Reference
    private transient List<OAuthProviderSettingsConfig> oAuthProviderSettingsConfigs;

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    @Reference
    private transient PublishUserAddedChangedListenerConfig publishUserAddedChangedListenerConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public void onChange(List<ResourceChange> changes) {

        if (null != changes) {
            if (this.runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {

                if (publishUserAddedChangedListenerConfig.isDisable_execution()) {
                    logger.warn("listener is disabled via event var. exiting");
                    return;
                }

                logger.trace("in PublishUserAddedChangedListener");

                changes.forEach(change -> {

                    String changePath = change.getPath();

                    if (!changePath.contains("rep:cache")) {

                        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                            Resource resource = serviceResourceResolver.getResource(changePath);

                            if (null == resource) {
                                logger.error("cannot get resource for path {}", changePath);
                            } else {

                                // capture last modified here, but let critical check for rep:externalId run regardless
                                boolean lastModifiedByNoTriggerAccount = CAFUtils.isLastModifiedByNoTriggerAccount(resource);

                                ModifiableValueMap properties = resource.adaptTo(ModifiableValueMap.class);

                                if (null == properties) {
                                    logger.warn("properties = null. exiting.");
                                }
                                else {
                                    // set external id, if needed
                                    boolean hasChanges = setExternalId(properties, changePath, serviceResourceResolver);

                                    if (hasChanges) {
                                        resource.getResourceResolver().commit();
                                    }

                                    if (lastModifiedByNoTriggerAccount) {
                                        logger.debug("{} was last modified by no-trigger service account. exiting.", changePath);
                                        return;
                                    }

                                    // ensure caf default group on user
                                    jobEnsureCAFDefaultGroup(changePath);

                                    if (!publishUserAddedChangedListenerConfig.isDisable_user_sync()) {
                                        if (!changePath.contains(".tokens")) {
                                            // save groups list on node
                                            jobSaveGroupMembershipsToProfile(changePath);

                                            // send user node to author for any updates
                                            jobSendUserNodeInfoToAuthor(changePath);
                                        }
                                    }
                                }
                            }

                        } catch (PersistenceException | RepositoryException e) {
                            logger.error("listener error", e);
                        }
                    }
                });
            }
        }
    }

    /**
     * establish external id for oauth users. Property is used during oauth auth
     * to associate the user's AEM account (regardless of user id) to the oauth id.
     * oauth ids are email addresses.
     * @param properties
     * @param nodePath
     * @param serviceResourceResolver
     * @return
     */
    private boolean setExternalId(ModifiableValueMap properties, String nodePath, ResourceResolver serviceResourceResolver) {
        boolean hasChanges = false;

        String id = "";

        try {
            if (Objects.requireNonNull(properties.get(JcrConstants.JCR_PRIMARYTYPE, String.class)).equalsIgnoreCase("rep:User")) {
                id = properties.get("rep:authorizableId", String.class);
                assert id != null;

                if (id.contains("@")) { // ignore for any SSO, system or service users not added by email address.

                    String externalId = properties.get("rep:externalId", String.class);

                    if (null == externalId) {

                        String site = CAFConstants.USER_SITE_VALUE_CAF;

                        Resource profileNode = serviceResourceResolver.getResource(nodePath + "/profile");
                        if (null != profileNode) {
                            ValueMap profileNodeMap = profileNode.getValueMap();
                            if (profileNodeMap.containsKey(CAFConstants.REG_INPUT_SITE)) {
                                site = profileNodeMap.get(CAFConstants.REG_INPUT_SITE, String.class);
                            }
                        }

                        TenantUtils.Tenant tenant = TenantUtils.GetTenant(site);
                        OAuthProviderSettingsConfig oAuthProviderSettingsConfig = TenantUtils.GetTenantOAuthProviderConfig(tenant, oAuthProviderSettingsConfigs);
                        assert oAuthProviderSettingsConfig != null;

                        String oauthConfigId = oAuthProviderSettingsConfig.getOauth_config_id();

                        // start with user id
                        externalId = properties.get("rep:authorizableId", String.class);

                        if (StringUtils.isNotEmpty(externalId)) {
                            // remove any site prefix, if not CAF
                            if (StringUtils.isNotEmpty(site) && !site.equalsIgnoreCase(TenantUtils.Tenant.CAF.name())) {
                                String siteSuffix = TenantUtils.GetSiteSuffix(site);
                                if (externalId.endsWith(siteSuffix)) {
                                    externalId = StringUtils.substringBefore(externalId, siteSuffix);
                                }
                            }

                            // append semicolon and oauth config id
                            externalId += ";" + oauthConfigId;

                            properties.put("rep:externalId", externalId);
                            properties.put(JcrConstants.JCR_LAST_MODIFIED_BY, CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER);
                            hasChanges = true;
                        }

                        logger.info("rep:e and last modified updated for {} with {}", id, oauthConfigId);
                    }
                }
            }
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            logger.error("error saving external id " + id, e);
        }

        logger.trace("exiting");

        return hasChanges;
    }

    private void jobEnsureCAFDefaultGroup(String userNodePath) throws RepositoryException {

        Map<String, Object> message = new HashMap<>();
        message.put(CAFConstants.USER_NODE_PATH, userNodePath);

        // commented while resolving CAF_DEFAULT issues. CAF_DEFAULT being considered for being removed completely.
        //jobManager.addJob(CAFConstants.TOPIC_ENSURE_CAF_DEFAULT_GROUP, message);
    }

    private void jobSaveGroupMembershipsToProfile(String userNodePath) throws RepositoryException {

        Map<String, Object> message = new HashMap<>();
        message.put(CAFConstants.USER_NODE_PATH, userNodePath);

        jobManager.addJob(CAFConstants.TOPIC_SAVE_GROUPS_TO_PROFILE_NODE, message);
    }

    private void jobSendUserNodeInfoToAuthor(String userNodePath) {

        Map<String, Object> message = new HashMap<>();
        message.put(CAFConstants.USER_NODE_PATH, userNodePath);

        logger.trace("user node path is {}", userNodePath);

        jobManager.addJob(CAFConstants.TOPIC_USER_SYNC_SENDER, message);
    }

}
