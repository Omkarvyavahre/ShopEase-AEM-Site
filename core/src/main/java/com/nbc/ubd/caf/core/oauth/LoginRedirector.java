package com.nbc.ubd.caf.core.oauth;

import com.adobe.granite.auth.oauth.OAuthManager;
import com.adobe.granite.auth.oauth.Provider2;
import com.adobe.granite.auth.oauth.ProviderConfig;
import com.adobe.granite.auth.oauth.ProviderConfigManager;
import com.day.crx.security.token.TokenCookie;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.nbc.ubd.caf.core.config.DomainConfig;
import com.nbc.ubd.caf.core.config.OAuthProviderSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.auth.core.spi.AuthenticationHandler;
import org.apache.sling.auth.core.spi.AuthenticationInfo;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.scribe.utils.OAuthEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component(
		service = AuthenticationHandler.class,
		immediate = true,
		name = "CAFLoginSelectorHandler",
		property = { AuthenticationHandler.PATH_PROPERTY + "=/",
				Constants.SERVICE_DESCRIPTION + "=CAF Login Selector Handler",
				Constants.SERVICE_RANKING + ":Integer=" + Integer.MAX_VALUE
		})
public class LoginRedirector implements AuthenticationHandler {

	@Reference
	private ResourceResolverFactory resourceResolverFactory;

	@Reference
	private ProviderConfigManager configManager;

	@Reference
	private transient OAuthManager oauthManager;

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient List<DomainConfig> domainConfigs;

	@Reference
	private List<OAuthProviderSettingsConfig> oAuthProviderSettingsConfigs;

	private static Cache<Object, UserLoggingInPOJO> requestCache;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private String oauth_config_id;

	private String[] getPublicURLs() {
		// list of paths to ignore when handling the request, checking if they are equal.
		//  ***ALSO REVIEW*** the config.publish settings at org.apache.sling.engine.impl.auth.SlingAuthenticator **/
		Collection<String> filterURLs = new ArrayList<>(Arrays.asList(new String[]{
				"/libs/granite/core/content/login.html", //NOSONAR
				"/libs/granite/csrf/token.json", //NOSONAR
				"/crx/de",
				"/crx/packmgr/service.jsp",
				"/system/console",
				"/j_security_check",
				"/content/asset-share-commons/perf-test-j7d3aluhdt36.html",
				"/content/asset-share-commons/login.html",
				"/content/asset-share-commons/register.html",
				"/content/dam/public",
				"/oauth/callback/j_security_check",
				"/conf/caf/services/public",
				"/conf/caf/services/redirect-saml",
				"/conf/caf/services/redirect-saml-ulh",
				"/content/test-site",

				"/content/nbcu-pe-licensees/login.html",
				"/content/nbcu-pe-licensees/register.html"
		}));

		return filterURLs.toArray(new String[0]);
	}

	@Override
	public boolean requestCredentials(final HttpServletRequest httpServletRequest,
									  final HttpServletResponse httpServletResponse) throws IOException {

		/** This method is only entered if there is not already a logged in session, from any source.
		 *
		 * If this method returns false:
		 *		User not authorized by this handler.
		 *		Then relies on resource's anonymous access setting tree, and the sso and oauth handlers review the request.
		 *	If this method returns true:
		 *		The request relies on resource's anonymous setting tree only, and does not involve the sso and oauth handlers.
		 **/

		// exit if author mode. return false to confirm that this handler did not authorize the user
		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
			return false;
		}

		final String requestQueryString = httpServletRequest.getQueryString();

		final String requestURI = httpServletRequest.getRequestURI();

		logger.debug("oauth: requesting credentials {}", requestURI);
		logger.debug("oauth: Query String from the request : {} ", requestQueryString);

		String pathWithQuerystring = CAFUtils.GetPathWithQuerystring(httpServletRequest);

		// Get the domain config for
		DomainConfig domainConfig = TenantUtils.GetTenantDomainConfigFromURI(requestURI, pathWithQuerystring, domainConfigs, httpServletRequest);
		if (null == domainConfig) {
			logger.error("cannot get DomainConfig based on request to domain {} with path and querystring {}", httpServletRequest.getServerName(), pathWithQuerystring);
		} else {
			logger.debug("oauth: domain config derived from the request : {} ", domainConfig.getId());

			// list of paths to ignore when handling the request, checking if they are equal.

			/**  ***ALSO REVIEW*** the allowed path config settings at org.apache.sling.engine.impl.auth.SlingAuthenticator **/

			final String[] publicURLsArray = getPublicURLs();

			// if it's a specified anonymous resource from the list above, return false to reject the need to authenticate
			if (!doRedirect(publicURLsArray, requestURI)) {
				logger.debug("oauth: Request URI {} is in the configuration to not be redirected", requestURI);
				return false;
			}

			// default to the login page if not in login servlet
			if (!StringUtils.equalsIgnoreCase(httpServletRequest.getRequestURI(), CAFConstants.OAUTH_FORCE_LOGIN_SERVLET_PATH)) {

				// set redirection cookie using original requested uri + querystring, for saml
				CAFUtils.CookieUtils.CreateCookie(CAFConstants.SAML_REQUEST_PATH, pathWithQuerystring, httpServletResponse);

				// used to select the oauth profile
				CAFUtils.CookieUtils.CreateCookie(CAFConstants.USER_SITE_COOKIE_NAME, domainConfig.getId(), httpServletResponse);

				// get login page redirect from found domain config
				String redirectURI = domainConfig.getLogin_page_uri();

				// redirect
				httpServletResponse.sendRedirect(redirectURI + "?loc=" + URLEncoder.encode(pathWithQuerystring, "UTF-8"));
			}

			// handle external oauth
			String redirectURL;

			// reset the oauth value
			oauth_config_id = "";

			// grab the desired policy from the policy-config parameter
			String incomingPolicy = httpServletRequest.getParameter("policy-config");
			if (StringUtils.isNotEmpty(incomingPolicy)) {
				oauth_config_id = incomingPolicy;
				logger.debug("oauth: incoming policy found: {}", oauth_config_id);
			} else {
				logger.debug("oauth: incoming policy not found");
			}

			if (StringUtils.isEmpty(oauth_config_id)) {
				TenantUtils.Tenant tenant = TenantUtils.GetTenant(domainConfig.getId());
				OAuthProviderSettingsConfig oAuthProviderSettingsConfig = TenantUtils.GetTenantOAuthProviderConfig(tenant, oAuthProviderSettingsConfigs);
				assert oAuthProviderSettingsConfig != null;

				// set oauth id based on URI path
				oauth_config_id = oAuthProviderSettingsConfig.getOauth_config_id();
				logger.debug("oauth: oauth config id: {}", oauth_config_id);
			}

			final ProviderConfig providerConfig = configManager.getProviderConfig(oauth_config_id);
			if (providerConfig != null) {
				redirectURL = getRedirectURL(providerConfig, requestURI, requestQueryString);
				logger.debug("oauth: provider configuration found. redirecting to {}", redirectURL);

				httpServletResponse.sendRedirect(redirectURL);

			} else {
				logger.debug("oauth: provider configuration not found, didn't redirect");
				return false;
			}
		}

		return true;
	}

	/**
	 * Method to match the URI pattern and return a boolean. The boolean value is used to decide whether a redirect URL
	 * is needed or the URL entered can be continued for processing.
	 *
	 * @param filterUrls
	 * @param uri
	 * @return
	 */
	public boolean doRedirect(final String[] filterUrls, final String uri) {
		for (final String filter : filterUrls) {
			if (filter.equalsIgnoreCase(uri) || uri.startsWith(filter)) {
				return false;
			}
		}
		return true;
	}

	@Override
	public AuthenticationInfo extractCredentials(final HttpServletRequest httpServletRequest,
												 final HttpServletResponse httpServletResponse) {
		logger.trace("oauth: extracting creds, returning null");
		return null;
	}

	@Override
	public void dropCredentials(final HttpServletRequest request, final HttpServletResponse response) throws IOException {

		logger.debug("dropping credentials requestUri {}", request.getRequestURI());
		logger.debug("dropping credentials serverName {}", request.getServerName());

		String oauthClientID = TokenCookie.getCookie(request, "oauth-authid");
		if (StringUtils.isEmpty(oauthClientID)) {
			DomainConfig domainConfig = TenantUtils.GetTenantDomainConfigFromURI(
					request.getRequestURI()
					, CAFUtils.GetPathWithQuerystring(request)
					, domainConfigs
					, request);
			TenantUtils.Tenant tenant = TenantUtils.GetTenant(domainConfig.getId());
			OAuthProviderSettingsConfig oAuthProviderSettingsConfig = TenantUtils.GetTenantOAuthProviderConfig(tenant, oAuthProviderSettingsConfigs);
			oauthClientID = oAuthProviderSettingsConfig.getOauth_config_id();
		}
		for (Cookie cookie : request.getCookies()) {
			cookie.setValue("");
			cookie.setMaxAge(0);
			cookie.setPath("/");
			response.addCookie(cookie);
		}
		Provider2 provider = (Provider2) oauthManager.getProvider(oauthClientID);
		final ProviderConfig providerConfig = configManager.getProviderConfig(oauthClientID);

		String redirectURI = provider.logout(providerConfig) + request.getScheme() + "://" + request.getServerName();
		logger.debug("dropped credentials and redirecting to {}", redirectURI);
		response.sendRedirect(redirectURI);
	}

	/**
	 * The method creates redirect URL.
	 *
	 * @param providerConfig Contains the provider configuration.
	 * @param requestURI     Request URI to be set as the state parameter value.
	 * @return Redirect URL
	 */
	public String getRedirectURL(final ProviderConfig providerConfig, final String requestURI,
								 final String requestQueryString) {

		logger.debug("in getRedirectURL");
		if (null != providerConfig) {
			final StringBuilder buildURL = new StringBuilder();
			buildURL.append("/").append(CAFConstants.JSECURITYCHECK).append(CAFConstants.QUESTION_MARK)
					.append(CAFConstants.PROVIDER).append(CAFConstants.EQUALS_TO)
					.append(providerConfig.getClientId()).append(CAFConstants.AMPERSAND)
					.append(CAFConstants.CONFIG_ID).append(CAFConstants.EQUALS_TO)
					.append(providerConfig.getConfigId());
			if (StringUtils.isNotEmpty(requestURI)) {
				if (StringUtils.isNotEmpty(requestQueryString)) {
					final String requestURIWithQueryString = requestURI.concat(CAFConstants.QUESTION_MARK)
							.concat(requestQueryString.replace(CAFConstants.OAUTH_QUERYSTRING, ""));
					logger.debug("Redirecting to URL with query string {}", requestURIWithQueryString);
					buildURL.append(CAFConstants.AMPERSAND).append(CAFConstants.STATE)
							.append(CAFConstants.EQUALS_TO).append(OAuthEncoder.encode(requestURIWithQueryString));
				} else {
					buildURL.append(CAFConstants.AMPERSAND).append(CAFConstants.STATE)
							.append(CAFConstants.EQUALS_TO).append(OAuthEncoder.encode(requestURI));
				}
			}
			return buildURL.toString();
		}
		return StringUtils.EMPTY;
	}

	@Activate
	public void start() {
		requestCache = CacheBuilder.newBuilder()
				.removalListener(notification -> logger.info("Removing the cache value: [{}]", notification.getValue()))
				.expireAfterWrite(60, TimeUnit.MINUTES)
				.build();
	}

	public Cache<Object, UserLoggingInPOJO> getRequestCache() {
		return this.requestCache;
	}
}
