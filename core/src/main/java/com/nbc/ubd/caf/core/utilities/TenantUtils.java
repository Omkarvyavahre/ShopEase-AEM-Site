package com.nbc.ubd.caf.core.utilities;

import com.nbc.ubd.caf.core.config.DomainConfig;
import com.nbc.ubd.caf.core.config.OAuthAzureRegistrationSettingsConfig;
import com.nbc.ubd.caf.core.config.OAuthProviderSettingsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.InvalidSyntaxException;
import org.osgi.framework.ServiceReference;
import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.scribe.model.OAuthConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Dictionary;
import java.util.List;

public class TenantUtils {

    private static final Logger logger = LoggerFactory.getLogger(TenantUtils.class);

    public enum Tenant {
        CAF, ULH
    }

    public static TenantUtils.Tenant GetTenant(String site) {
        for (TenantUtils.Tenant tenant : TenantUtils.Tenant.values()) {
            if (site.equalsIgnoreCase(tenant.name())) {
                return tenant;
            }
        }

        // default to CAF
        return Tenant.CAF;
    }

    public static DomainConfig GetTenantDomainConfigFromURI(final String requestURI, final String pathWithQuerystring, List<DomainConfig> domainConfigs, HttpServletRequest request) {

        final String currentHost = request.getServerName();

        for (DomainConfig domainConfig : domainConfigs) {
            final String host = domainConfig.getDomain_name();
            final String qSHook = domainConfig.getLogin_querystring_hook();
            final String contentRoot = domainConfig.getContent_root();

            if (StringUtils.isNotEmpty(currentHost)
                    && (StringUtils.isNotEmpty(host) && currentHost.equalsIgnoreCase(domainConfig.getDomain_name())
                    || requestURI.equalsIgnoreCase("/" + domainConfig.getId())
                    || (StringUtils.isNotEmpty(qSHook) && StringUtils.containsAnyIgnoreCase(pathWithQuerystring, "?" + qSHook, "&" + qSHook))
                    || (StringUtils.isNotEmpty(contentRoot) && StringUtils.containsIgnoreCase(requestURI, contentRoot)))) {

                return domainConfig;
            }
        }

        // default to CAF
        for (DomainConfig domainConfig : domainConfigs) {
            if (domainConfig.getId().equalsIgnoreCase(Tenant.CAF.name())) {
                return domainConfig;
            }
        }

        return null;
    }

    public static String GetOauthPValueBasedOnConfigId(OAuthConfig oauthConfig) {

        String p = "";

        String filter = "(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + CAFConstants.OAUTH_FACTORY_PID_DOMAINCONFIGS + ")";

        // cannot inject configs into the OAuth low-level processes. Gather and find configs using FrameworkUtil.
        final BundleContext bundleContext = FrameworkUtil.getBundle(CAFUtils.class).getBundleContext();
        ServiceReference<?> configAdminRef = bundleContext.getServiceReference(ConfigurationAdmin.class.getName());
        ConfigurationAdmin configAdmin = (ConfigurationAdmin) bundleContext.getService(configAdminRef);

        try {
            String defaultP = "";

            // List configurations matching the filter
            Configuration[] configs = configAdmin.listConfigurations(filter);
            if (configs != null) {
                for (Configuration oDomainConfig : configs) {
                    // Extract the necessary properties from Configuration
                    Dictionary<String, ?> properties = oDomainConfig.getProperties();
                    if (properties != null) {
                        String clientId = GetAEMCloudManagerEnvVarString ((String) properties.get(CAFConstants.OAUTH_CLIENT_ID));
                        String pValue =  GetAEMCloudManagerEnvVarString ((String) properties.get(CAFConstants.OAUTH_P_VALUE));
                        String domainConfigId = (String) properties.get(CAFConstants.ID);

                        // If this configuration matches the oauth client id, set the value
                        if (StringUtils.isNotEmpty(clientId) && clientId.equalsIgnoreCase(oauthConfig.getApiKey())) {
                            p = pValue;
                        }
                        // Set the default P if the domain ID matches
                        if (StringUtils.isNotEmpty(domainConfigId) && domainConfigId.equalsIgnoreCase(Tenant.CAF.name())) {
                            defaultP = pValue;
                        }
                    }
                }
            }

            // If no matching oauth_p_value found, fallback to the default value
            if (StringUtils.isEmpty(p)) {
                p = defaultP;
                logger.warn("using default p value {}", p);
            }
        } catch (IOException | InvalidSyntaxException e) {
            logger.error("Error getting oauth p value: {}", e.getMessage(), e);
        }

        return p;
    }

    public static String GetAEMCloudManagerEnvVarString(String lookupString) {

        if (!lookupString.startsWith("$")) {
            return lookupString;
        }

        String value = "";

        lookupString = lookupString.replaceAll("\\$\\[env:", "").replaceAll("default=", "").replaceAll("]", "");

        String[] parts = lookupString.split(";");
        if (parts.length > 1) {
            // set default
            value = parts[1];
        }

        String envVal = System.getenv(parts[0]);
        if (StringUtils.isNotEmpty(envVal)) {
            value = envVal;
        }

        return value;
    }

    public static OAuthAzureRegistrationSettingsConfig GetTenantRegConfig(Tenant tenant, List<OAuthAzureRegistrationSettingsConfig> regConfigs) {

        for (OAuthAzureRegistrationSettingsConfig _regConfig : regConfigs) {
            if (_regConfig.getId().equalsIgnoreCase(tenant.name())) {
                return _regConfig;
            }
        }

        // default to CAF
        for (OAuthAzureRegistrationSettingsConfig _regConfig : regConfigs) {
            if (_regConfig.getId().equalsIgnoreCase(Tenant.CAF.name())) {
                return _regConfig;
            }
        }

        return null;
    }

    public static OAuthProviderSettingsConfig GetTenantOAuthProviderConfig(Tenant tenant, List<OAuthProviderSettingsConfig> configs) {

        for (OAuthProviderSettingsConfig _config : configs) {
            if (_config.getId().equalsIgnoreCase(tenant.name())) {
                return _config;
            }
        }

        // default to CAF
        for (OAuthProviderSettingsConfig _config : configs) {
            if (_config.getId().equalsIgnoreCase(Tenant.CAF.name())) {
                return _config;
            }
        }

        return null;
    }

    public static String GetSiteSuffix(String site) {
        return "_" + site.toLowerCase();
    }

    public static String GetUserIdFromEmail(String email, String site) {
        TenantUtils.Tenant tenant = TenantUtils.GetTenant(site);

        // if not CAF, set user id prefix
        String userId = email;
        if (!tenant.name().equalsIgnoreCase(TenantUtils.Tenant.CAF.name())) {
            userId = userId + TenantUtils.GetSiteSuffix(site);
        }

        return userId;
    }
}
