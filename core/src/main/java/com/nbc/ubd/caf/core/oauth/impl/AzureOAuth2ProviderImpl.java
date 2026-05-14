package com.nbc.ubd.caf.core.oauth.impl;

import com.adobe.granite.auth.oauth.Provider;
import com.adobe.granite.auth.oauth.ProviderType;
import com.adobe.granite.security.user.UserPropertiesService;
import com.day.cq.commons.Externalizer;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.OAuthProviderSettingsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.*;
import org.scribe.builder.api.Api;
import org.scribe.model.OAuthRequest;
import org.scribe.model.Response;
import org.scribe.model.Verb;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.json.JsonException;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component(service = Provider.class)
public class AzureOAuth2ProviderImpl implements Provider {

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	private UserPropertiesService userPropertiesService;

	@Reference(cardinality = ReferenceCardinality.MANDATORY, policy = ReferencePolicy.STATIC)
	private ResourceResolverFactory resolverFactory;

	@Reference
	private Externalizer externalizer;

	@Reference
	private List<OAuthProviderSettingsConfig> oAuthProviderSettingsConfigs;

	private final Api api = new AzureOAuth2Api();

    private String name;
	private String detailsUrl;

	private static final String DETAILS_URL_SUFFIX = CAFConstants.OAUTH_OAP_SERVLET_URL;

	@Override
	public String getId() {
		// Always use the same provider id. Set it to the same within each provider settings config.
		// Because they are all the same, get the first one in the factory item list.
		for (OAuthProviderSettingsConfig config : oAuthProviderSettingsConfigs) {
			return config.getProvider_id();
		}
		return "";
	}

	@Override
	public String getName() {
		return this.name;
	}

	@Override
	public ProviderType getType() {
		return ProviderType.OAUTH2;
	}

	@Override
	public Api getApi() {
		return this.api;
	}

	@Override
	public String getDetailsURL() {
		return detailsUrl + "?r=1";
	}

	@Override
	public String[] getExtendedDetailsURLs(String scope) {
		return new String[]{detailsUrl + "?r=2"};
	}

	@Override
	public String[] getExtendedDetailsURLs(String scope, String userId, Map<String, Object> props) {
		return new String[0];
	}

	public String mapProperty(String property) {
		if ("given_name".equals(property))
			return "profile/givenName";
		else if ("family_name".equals(property))
			return "profile/familyName";
		else if ("email".equals(property))
			return "profile/email";

		return getPropertyPath(property);
	}

	@Override
	public String mapUserId(final String userId, final Map<String, Object> props) {
		String userName = (String) props.get(getPropertyPath("id"));

		// logging
		logger.debug("oauth: in mapUserId for userId {} and userName {}", userId, userName);
		String sMap = "";
		for (Map.Entry<String, Object> entry : props.entrySet()) {
			if (StringUtils.isNotEmpty(sMap)) {
				sMap += "; ";
			}
			sMap += entry.getKey() + "=" + entry.getValue();
		}
		logger.debug("oauth: properties: {}", sMap);


		if (null == userName || userName.isEmpty()) {
			userName = userId;
		}
		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			assert userManager != null;
			User user = (User) userManager.getAuthorizable(userName);
			if (null != user) {
				userName = user.getID();
			}
		} catch (RepositoryException ignored) {
		}
		return userName;
	}

	protected String getPropertyPath(final String property) {
		return "profile/" + property;
	}

	@Override
	public String getUserFolderPath(String userId, String clientId, Map<String, Object> props) {

		StringBuilder sb = new StringBuilder(getId());
		if (userId != null)
			sb.append("/").append(userId.substring(0, 4));
		return sb.toString();
	}

	@Override
	public Map<String, Object> mapProperties(String srcUrl, String clientId, Map<String, Object> existing,
											 Map<String, String> newProperties) {
		Map<String, Object> mapped = new HashMap<>();
		mapped.putAll(existing);
		for (Map.Entry<String, String> prop : newProperties.entrySet()) {
			if (prop.getKey().equals("elements"))
				mapped.put(mapProperty(prop.getKey()), parseEmailResponse(prop.getValue()));
			else
				mapped.put(mapProperty(prop.getKey()), prop.getValue());
		}
		return mapped;
	}

	@Override
	public String getAccessTokenPropertyPath(String clientId) {
		return "profile/app-" + clientId;
	}

	@Override
	public User getCurrentUser(SlingHttpServletRequest request) {
		Authorizable authorizable = request.adaptTo(Authorizable.class);
		if (authorizable != null && !authorizable.isGroup())
			return (User) authorizable;
		return null;
	}

	/**
	 * Called after a user is created by Granite
	 *
	 * @param user
	 */
	@Override
	public void onUserCreate(final User user) {

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.OAUTH_SERVICE_USER)) {

			Session session = serviceResourceResolver.adaptTo(Session.class);

			if (null != session && null != user) {
				session.refresh(true);

				final Node userNode = session.getNode(userPropertiesService.getAuthorizablePath(user.getID()));

				if (null != userNode) {
					final Node profNode = userNode.getNode("profile");

					if (null != profNode) {

						if (user.hasProperty("profile/givenName")) {
							String firstName = user.getProperty("profile/givenName")[0].getString();
							profNode.setProperty("givenName", firstName);
						}

						if (user.hasProperty("profile/familyName")) {
							String lastName = user.getProperty("profile/familyName")[0].getString();
							profNode.setProperty("familyName", lastName);
						}

						if (user.hasProperty("profile/email")) {
							String email = user.getProperty("profile/email")[0].getString();
							profNode.setProperty("email", email);
						}

						if (user.hasProperty("profile/site")) {
							String site = user.getProperty("profile/site")[0].getString();
							profNode.setProperty("site", site);
						}

						session.refresh(true);
						session.save();
					}
				}
			}

		} catch (final RepositoryException e) {
			logger.error("onUserCreate: failed to copy profile properties to cq profile", e);
		}
	}

	@Override
	public void onUserUpdate(User user) {
		onUserCreate(user);
	}

	@Override
	public OAuthRequest getProtectedDataRequest(String url) {
		return new OAuthRequest(Verb.POST, url);
	}


	@Override
	public Map<String, String> parseProfileDataResponse(Response response) throws IOException {
		String body;
		try {
			body = response.getBody();
			JsonObject json = new Gson().fromJson(body, JsonObject.class);
			Map<String, String> newProps = new HashMap<>();
			for (String key : json.keySet()) {
				newProps.put(key, json.get(key).getAsString());
			}
			return newProps;
		} catch (JsonException je) {
			throw new IOException(je.toString());
		}
	}


	public String parseEmailResponse(String jsonEmailResponse) {

		String email = null;
		try {
			JsonArray json = new Gson().fromJson(jsonEmailResponse, JsonArray.class);
			email = json.get(0).getAsJsonObject().get("handle~").getAsJsonObject().get("emailAddress").getAsString();

		} catch (JsonException je) {
			logger.error("json exception", je);
		}

		return email;
	}

	public String getUserIdProperty() {
		return "id";
	}

	public String getOAuthIdPropertyPath(String clientId) {
		return "oauth/oauthid-" + clientId;
	}

	public String getValidateTokenUrl(String clientId, String token) {
		this.logger.info("This provider doesn't support the validation of a token");
		return null;
	}

	public boolean isValidToken(String responseBody, String clientId, String tokenType) {
		this.logger.info("This provider doesn't support the validation of a token");
		return false;
	}

	public String getUserIdFromValidateTokenResponseBody(String responseBody) {
		this.logger.info("This provider doesn't support the validation of a token");
		return null;
	}

	public String getErrorDescriptionFromValidateTokenResponseBody(String responseBody) {
		this.logger.info("This provider doesn't support the validation of a token");
		return null;
	}

	@Activate
	protected void activate(final ComponentContext componentContext) throws LoginException {
		name = getClass().getSimpleName();

		Map<String, Object> resolverParam = Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, CAFConstants.SUBSERVICE_WRITE);
		ResourceResolver serviceUserResolver = resolverFactory.getServiceResourceResolver(resolverParam);

		detailsUrl = externalizer.publishLink(serviceUserResolver, "/") + DETAILS_URL_SUFFIX;
	}
}
