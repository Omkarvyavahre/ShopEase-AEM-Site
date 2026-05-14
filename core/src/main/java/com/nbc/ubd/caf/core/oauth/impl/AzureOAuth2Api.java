package com.nbc.ubd.caf.core.oauth.impl;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.scribe.builder.api.DefaultApi20;
import org.scribe.extractors.AccessTokenExtractor;
import org.scribe.model.OAuthConfig;
import org.scribe.oauth.OAuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AzureOAuth2Api extends DefaultApi20 {

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	protected AzureOAuth2Api() {
	}

	private static class InstanceHolder {
		private static final AzureOAuth2Api INSTANCE = new AzureOAuth2Api();
	}

	public static AzureOAuth2Api instance() {
		return InstanceHolder.INSTANCE;
	}

	/**
	 * Returns the access token extractor.
	 * 
	 * @return access token extractor
	 */
	@Override
	public AccessTokenExtractor getAccessTokenExtractor() {
		return new AzureOAuth2IdTokenExtractorImpl();
	}

	/**
	 * Returns the URL that receives the access token requests.
	 * 
	 * @return access token URL
	 */
	@Override
	public String getAccessTokenEndpoint() {
		return "/token";
	}

	/**
	 * Returns the URL where you should redirect your users to authenticate your
	 * application.
	 *
	 * @param config OAuth 2.0 configuration param object
	 * @return the URL where you should redirect your users
	 */
	@Override
	public String getAuthorizationUrl(OAuthConfig config) {
		String AUTHORIZATION_URL = CAFConstants.OAUTH_AUTHORIZATION_URL_TEMPLATE;

		String p = TenantUtils.GetOauthPValueBasedOnConfigId(config);

		AUTHORIZATION_URL += p;

		String rUrl = String.format(AUTHORIZATION_URL, config.getApiKey(), config.getCallback(), config.getScope());
		logger.trace("oauth: authorization url: {}", rUrl);
		return rUrl;
	}

	/**
	 * {@inheritDoc}
	 */
	public OAuthService createService(OAuthConfig config) {
		return new AzureOauth2ServiceImpl(this, config);
	}

}
