package com.nbc.ubd.caf.core.services.impl;

import com.adobe.granite.crypto.CryptoException;
import com.adobe.granite.crypto.CryptoSupport;
import com.day.cq.commons.Externalizer;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.config.UserPreferencesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Session;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicReference;

@Component(service = UserPreferencesService.class, immediate = true, property = {
		Constants.SERVICE_DESCRIPTION + "=User Preferences Service" })
public class UserPreferencesServiceImpl implements UserPreferencesService {

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	@Reference
	private transient UserPreferencesConfig userPreferencesConfig;

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient Externalizer externalizer;

	@Reference
	private transient CryptoSupport cryptoSupport;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	public AzureUserPreferencesModel getUserPreferences(String email, Session session, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {

		AzureUserPreferencesModel model = new AzureUserPreferencesModel();

		boolean retrievedFromCookie = false;

		try {
			if (userPreferencesConfig.isCookies_enabled()) {
				// use encrypted cookie value if exists
				String cookieVal = CAFUtils.CookieUtils.GetDecryptedCookieValue(CAFConstants.USER_PREFERENCES_COOKIE_NAME, httpServletRequest, cryptoSupport);

				if (StringUtils.isNotEmpty(cookieVal)) {
					model = new Gson().fromJson(cookieVal, AzureUserPreferencesModel.class);

					retrievedFromCookie = true;
				}
			}
			else {
				CAFUtils.CookieUtils.DeleteCookie(CAFConstants.USER_PREFERENCES_COOKIE_NAME, httpServletRequest, httpServletResponse);
			}
		} catch (CryptoException | JsonSyntaxException e) {
			logger.warn("error getting cookie value for user preferences. Deleting cookie. Message: {}", e.getMessage());
			CAFUtils.CookieUtils.DeleteCookie(CAFConstants.USER_PREFERENCES_COOKIE_NAME, httpServletRequest, httpServletResponse);
		}

		if (!retrievedFromCookie) {
			AtomicReference<AzureUserPreferencesModel> atomicPreferences = new AtomicReference<>(new AzureUserPreferencesModel());

			try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

				// get hostname via externalizer
				URL _url;
				if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
					_url = new URL(externalizer.authorLink(serviceResourceResolver, CAFConstants.BACKSLASH));
				} else {
					_url = new URL(externalizer.publishLink(serviceResourceResolver, CAFConstants.BACKSLASH));
				}
				String hostname = _url.getHost();

				JsonObject returnObject = new JsonObject();
				final String msgAttribute = CAFConstants.MSG;

				if (StringUtils.isEmpty(email) && null != session) {
					email = CAFUtils.getUserIdAsEmailOrIdFromProfile(session);
				}

				if (StringUtils.isNotEmpty(email)) {
					try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
						final String azureGetCollectionsUrl = azureFunctionsConfig.getAzure_base_url() + CAFConstants.AZURE_URI_GET_PREFERENCES;
						final String azureCode = azureFunctionsConfig.getAzure_key();
						final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

						URIBuilder builder = new URIBuilder(azureGetCollectionsUrl);
						builder.setParameter("i", email).setParameter("h", hostname);

						HttpGet httpGet = new HttpGet(builder.build());
						httpGet.setHeader("Accept", CAFConstants.APPLICATION_JSON);
						httpGet.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
						httpGet.setHeader(azureKeyHeader, azureCode);

						httpClient.execute(httpGet, response -> {
							if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {

								BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
								atomicPreferences.set(new Gson().fromJson(reader, AzureUserPreferencesModel.class));

								returnObject.addProperty(msgAttribute, "success");
							} else {
								String reason = response.getStatusLine().getReasonPhrase();
								returnObject.addProperty(msgAttribute, reason);
								logger.error("error from Azure get collections api: " + reason);
							}
							return response;
						});
					} catch (IOException | RuntimeException | URISyntaxException e) {
						String msg = "An error occurred getting user collections from Azure";
						logger.error(msg, e);
						returnObject.addProperty(msgAttribute, msg);
					}
				}

			} catch (MalformedURLException e) {
				logger.error("cannot get url from externalizer", e);
			}

			model = atomicPreferences.get();

			// save to cookie, encrypted
			try {
				if (userPreferencesConfig.isCookies_enabled()) {
					CAFUtils.CookieUtils.CreateEncryptedCookie(CAFConstants.USER_PREFERENCES_COOKIE_NAME, new Gson().toJson(model, AzureUserPreferencesModel.class), httpServletResponse, cryptoSupport);
				}
			}catch (CryptoException | JsonSyntaxException e) {
				logger.error("error saving user preference cookie", e);
			}
		}

		return model;
	}

	@Override
	public String GetUserPreferenceValue(String preferenceName, Collection<AzureUserPreferenceModel> preferences) {
		if (null != preferences && preferences.size() > 0) {
			for (AzureUserPreferenceModel pref : preferences) {
				if (pref.getName().equalsIgnoreCase(preferenceName)) {
					return pref.getValue();
				}
			}
		}
		return "";
	}

	@Override
	public AzureUserPreferencesModel upsertUserPreferences(AzureUserPreferencesModel preferences, SlingHttpServletResponse originalResponse) {

		AtomicReference<AzureUserPreferencesModel> returnedPreferences = new AtomicReference<>(new AzureUserPreferencesModel());

		JsonObject returnObject = new JsonObject();
		final String msgAttribute = CAFConstants.MSG;

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
			String azureUrl = azureFunctionsConfig.getAzure_base_url() + CAFConstants.AZURE_URI_UPSERT_PREFERENCES;

			final String azureCode = azureFunctionsConfig.getAzure_key();
			final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

			HttpPost httpPost = new HttpPost(azureUrl);

			final StringEntity entity = new StringEntity(new Gson().toJson(preferences));
			httpPost.setEntity(entity);

			httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
			httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
			httpPost.setHeader(azureKeyHeader, azureCode);

			httpClient.execute(httpPost, response -> {
				if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {

					BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
					returnedPreferences.set(new Gson().fromJson(reader, AzureUserPreferencesModel.class));

					returnObject.addProperty(msgAttribute, "success");

				} else {
					String reason = response.getStatusLine().getReasonPhrase();
					returnObject.addProperty(msgAttribute, reason);
					logger.error("error from Azure upsert user preferences api: " + reason);
				}
				return response;
			});
		} catch (IOException | RuntimeException e) {
			String msg = "An error occurred posting to azure upsert user preferences api";
			logger.error(msg, e);
			returnObject.addProperty(msgAttribute, msg);
		}

		AzureUserPreferencesModel finalModel = returnedPreferences.get();

		// save to cookie, encrypted
		try {
			CAFUtils.CookieUtils.CreateEncryptedCookie(CAFConstants.USER_PREFERENCES_COOKIE_NAME, new Gson().toJson(finalModel, AzureUserPreferencesModel.class), originalResponse, cryptoSupport);
		} catch (CryptoException | JsonSyntaxException e) {
			logger.error("error applying user preferences model as a cookie", e);
		}

		return finalModel;
	}
}
