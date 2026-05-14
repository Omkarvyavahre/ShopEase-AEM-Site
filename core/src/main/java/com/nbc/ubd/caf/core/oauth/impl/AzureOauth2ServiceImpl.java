package com.nbc.ubd.caf.core.oauth.impl;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.scribe.builder.api.DefaultApi20;
import org.scribe.model.*;
import org.scribe.oauth.OAuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AzureOauth2ServiceImpl implements OAuthService {

	private static final String VERSION = "2.0";

	private final DefaultApi20 api;
	private final OAuthConfig config;

	private final String urlPrefix;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	/**
	 * Default constructor
	 *
	 * @param api    OAuth2.0 api information
	 * @param config OAuth 2.0 configuration param object
	 */
	public AzureOauth2ServiceImpl(DefaultApi20 api, OAuthConfig config) {
		this.api = api;
		this.config = config;

		// use the prod B2C login URL if the config callback is assumed to be a prod url because it has nbcuni.com in it
		// otherwise use the stage B2C login url
		if (config.getCallback().contains(CAFConstants.NBCUNI_DOMAIN)) {
			this.urlPrefix = CAFConstants.OAUTH_AZURE_PROD_URL_PREFIX;
		} else {
			this.urlPrefix = CAFConstants.OAUTH_AZURE_NONPROD_URL_PREFIX;
		}
	}

	/**
	 * {@inheritDoc}
	 */
	public Token getAccessToken(Token requestToken, Verifier verifier) {

        logger.trace("oauth: oauth client id from service: {}", config.getApiKey());

		String p = TenantUtils.GetOauthPValueBasedOnConfigId(config);

		OAuthRequest request = new OAuthRequest(api.getAccessTokenVerb(), urlPrefix + api.getAccessTokenEndpoint());
		request.addQuerystringParameter(OAuthConstants.CLIENT_ID, config.getApiKey());
		request.addQuerystringParameter(OAuthConstants.CLIENT_SECRET, config.getApiSecret());
		request.addQuerystringParameter(OAuthConstants.CODE, verifier.getValue());
		request.addQuerystringParameter(OAuthConstants.REDIRECT_URI, config.getCallback());
		request.addQuerystringParameter("p", p);
		request.addQuerystringParameter("grant_type", "authorization_code");

		if (config.hasScope())
			request.addQuerystringParameter(CAFConstants.OAUTH_SCOPE, config.getScope());

		logger.trace("oauth: getAccessToken querystring = {}", request.getQueryStringParams().asFormUrlEncodedString());

		Response response = request.send();
		return api.getAccessTokenExtractor().extract(response.getBody());
	}

	/**
	 * {@inheritDoc}
	 */
	public Token getRequestToken() {
		throw new UnsupportedOperationException(
				"Unsupported operation, please use 'getAuthorizationUrl' and redirect your users there");
	}

	/**
	 * {@inheritDoc}
	 */
	public String getVersion() {
		return VERSION;
	}

	/**
	 * {@inheritDoc}
	 */
	public void signRequest(Token accessToken, OAuthRequest request) {
		request.addQuerystringParameter("oauth2_access_token", accessToken.getToken());
	}

	/**
	 * {@inheritDoc}
	 */
	public String getAuthorizationUrl(Token requestToken) {
		return urlPrefix + api.getAuthorizationUrl(config);
	}
}
