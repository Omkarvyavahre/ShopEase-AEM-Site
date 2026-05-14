package com.nbc.ubd.caf.core.services.impl;

import com.adobe.granite.asset.api.Asset;
import com.adobe.granite.asset.api.Rendition;
import com.day.cq.dam.api.DamConstants;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.OAuthAzureRegistrationSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureDeleteTOTPResponse;
import com.nbc.ubd.caf.core.pojos.AzureNewUserResponse;
import com.nbc.ubd.caf.core.pojos.TokenJsonResponse;
import com.nbc.ubd.caf.core.services.AzureRegistrationService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.conn.ssl.NoopHostnameVerifier;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.ssl.SSLContexts;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Component(service = AzureRegistrationService.class, immediate = true, property = {
		Constants.SERVICE_DESCRIPTION + "=Azure User Registration Service" })
public class AzureRegistrationServiceImpl implements AzureRegistrationService {

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private List<OAuthAzureRegistrationSettingsConfig> regConfigs;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	// bearer token request specific request variables
	private static final String PROP_AZURE_TOKEN_URL_KEY = "token_url_key";
	private static final String PROP_AZURE_TOKEN_CLIENT_ID_VALUE = "token_client_id";
	private static final String PROP_AZURE_TOKEN_CLIENT_SECRET_VALUE = "token_client_secret";
	private static final String AZURE_TOKEN_URL_HOST = "https://login.microsoftonline.com";
	private static final String AZURE_TOKEN_URL_SUFFIX = "oauth2/token";
	private static final String AZURE_GETTOKEN_CONTENT_TYPE_VALUE = "application/x-www-form-urlencoded";
	private static final String AZURE_CLIENT_ID_KEY = "client_id";
	private static final String AZURE_CLIENT_SECRET_KEY = "client_secret";
	private static final String AZURE_RESOURCE_KEY = "resource";
	private static final String AZURE_RESOURCE_VALUE = "https://management.azure.com/";
	private static final String AZURE_GRANT_TYPE_KEY = "grant_type";
	private static final String AZURE_GRANT_TYPE_VALUE = "client_credentials";
	private static final String PROP_AZURE_REGISTRATION_URL = "reg_url";
	private static final String PROP_JSON_BODY_APPLICATION_NAME = "reg_app_name";
	private static final String AZURE_AUTHORIZATION_NAME = "Authorization";
	private static final String AZURE_SUBSCRIPTION_KEY_NAME = "Ocp-Apim-Subscription-Key";
	private static final String JSON_BODY_APPLICATION_ID_NAME = "applicationId";
	private static final String JSON_BODY_USERTYPE_NAME = "userType";
	private static final String JSON_BODY_USERTYPE_VALUE = "external";
	private static final String JSON_BODY_REQUESTTYPE_NAME = "requestType";
	private static final String JSON_BODY_REQUESTTYPE_VALUE = "create";
	private static final String JSON_BODY_CREATEP_NAME = "createPassword";
	private static final boolean JSON_BODY_CREATEP_VALUE = true;

	// new user request body details object keys
	private static final String JSON_BODY_DETAILS_OBJECTNAME = "details";
	private static final String JSON_BODY_DETAILS_EMAIL_NAME = "email";
	private static final String JSON_BODY_DETAILS_GIVENNAME_NAME = "givenName";
	private static final String JSON_BODY_DETAILS_SURNAME_NAME = "surName";
	private static final String JSON_BODY_DETAILS_DISPLAYNAME_NAME = "displayName";
	private static final String AZURE_AUTHORIZATION_BEARER_WITH_SPACE = "Bearer ";

	private Collection<String> errorMessages = new ArrayList<>();

	private AtomicReference<String> getBearerToken(OAuthAzureRegistrationSettingsConfig regConfig) {

		errorMessages = new ArrayList<>();

		AtomicReference<String> bearerToken = new AtomicReference<>("");

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

			// get config details
			String azure_token_url_key = regConfig.getToken_url_key();
			String azure_token_client_id = regConfig.getClient_id();
			String azure_token_client_secret = regConfig.getClient_secret();

			// new user registration
			String azure_reg_url = regConfig.getReg_url();
			String azure_subscription_key = regConfig.getReg_sub_key();
			String json_body_application_name = regConfig.getReg_app_name();

			// bearer token config validation
			if (null == azure_token_url_key) {
				errorMessages.add(PROP_AZURE_TOKEN_URL_KEY + " config value not defined");
			}
			if (null == azure_token_client_id) {
				errorMessages.add(PROP_AZURE_TOKEN_CLIENT_ID_VALUE + " config value not defined");
			}
			if (null == azure_token_client_secret) {
				errorMessages.add(PROP_AZURE_TOKEN_CLIENT_SECRET_VALUE + " config value not defined");
			}
			// new user reg config validation
			if (null == json_body_application_name) {
				errorMessages.add(PROP_JSON_BODY_APPLICATION_NAME + " config value not defined");
			}
			if (null == azure_reg_url) {
				errorMessages.add(PROP_AZURE_REGISTRATION_URL + " config value not defined");
			}
			if (StringUtils.isEmpty(azure_subscription_key)) {
				errorMessages.add("azure sub key config value not defined");
			}

			if (!errorMessages.isEmpty()) {
				logger.error(errorMessages.toString());
			} else {

				// get bearer token
				try (CloseableHttpClient httpClient = HttpClients.createDefault()) {

					String azureTokenUrl = AZURE_TOKEN_URL_HOST
							+ CAFConstants.BACKSLASH + azure_token_url_key
							+ CAFConstants.BACKSLASH + AZURE_TOKEN_URL_SUFFIX;
					HttpPost httpPost = new HttpPost(azureTokenUrl);

					// set headers
					httpPost.setHeader(CAFConstants.CONTENT_TYPE, AZURE_GETTOKEN_CONTENT_TYPE_VALUE);

					// set body with required name/value pairs
					List<NameValuePair> params = new ArrayList<NameValuePair>(2);
					params.add(new BasicNameValuePair(AZURE_CLIENT_ID_KEY, azure_token_client_id));
					params.add(new BasicNameValuePair(AZURE_CLIENT_SECRET_KEY, azure_token_client_secret));
					params.add(new BasicNameValuePair(AZURE_RESOURCE_KEY, AZURE_RESOURCE_VALUE));
					params.add(new BasicNameValuePair(AZURE_GRANT_TYPE_KEY, AZURE_GRANT_TYPE_VALUE));
					httpPost.setEntity(new UrlEncodedFormEntity(params, StandardCharsets.UTF_8));

					httpClient.execute(httpPost, response -> {
						if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
							BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
							TokenJsonResponse bearerJsonResponse = new Gson().fromJson(reader, TokenJsonResponse.class);

							bearerToken.set(bearerJsonResponse.getAccess_token());
						} else {
							errorMessages.add(response.getStatusLine().getReasonPhrase());
						}
						return response;
					});
				} catch (IOException e) {
					logger.error("An error occurred posting to Azure to get bearer token", e);
					errorMessages.add(e.getMessage());
				}
			}
		}

		return bearerToken;
	}

	@Override
	public AzureNewUserResponse createUser(String email, String firstname, String lastname, TenantUtils.Tenant tenant) {
		AzureNewUserResponse returnResponse = new AzureNewUserResponse();

		OAuthAzureRegistrationSettingsConfig regConfig = TenantUtils.GetTenantRegConfig(tenant, regConfigs);

		if (null != regConfig) {
			String azure_token_client_id = regConfig.getClient_id();

			// new user registration
			String azure_reg_url = regConfig.getReg_url();
			String azure_subscription_key = regConfig.getReg_sub_key();
			String json_body_application_name = regConfig.getReg_app_name();

			AtomicReference<String> bearerToken = getBearerToken(regConfig);

			if (bearerToken.get().isEmpty()) {
				errorMessages.add("Bearer token is null or empty");
			} else {
				// construct the submission body payload
				JsonObject post = new JsonObject();
				post.addProperty(CAFConstants.APPLICATION_NAME, json_body_application_name);
				post.addProperty(JSON_BODY_APPLICATION_ID_NAME, azure_token_client_id);
				post.addProperty(JSON_BODY_USERTYPE_NAME, JSON_BODY_USERTYPE_VALUE);
				post.addProperty(JSON_BODY_REQUESTTYPE_NAME, JSON_BODY_REQUESTTYPE_VALUE);
				post.addProperty(JSON_BODY_CREATEP_NAME, JSON_BODY_CREATEP_VALUE);

				JsonObject postDetails = new JsonObject();
				postDetails.addProperty(JSON_BODY_DETAILS_EMAIL_NAME, email);
				postDetails.addProperty(JSON_BODY_DETAILS_GIVENNAME_NAME, firstname);
				postDetails.addProperty(JSON_BODY_DETAILS_SURNAME_NAME, lastname);

				// Determine displayName based on whether first or last name contain double byte characters
				String displayName;
				if (containsDoubleByte(firstname) || containsDoubleByte(lastname)) {
					displayName = "NBCU User";
				} else {
					displayName = firstname + " " + lastname;
				}
				postDetails.addProperty(JSON_BODY_DETAILS_DISPLAYNAME_NAME, displayName);

				post.add(JSON_BODY_DETAILS_OBJECTNAME, postDetails);

				// post to Azure to create account, using retrieved bearer token
				try (CloseableHttpClient httpClient = getHttpClient(regConfig)) {

					if (null != httpClient) {
						HttpPost httpPost = new HttpPost(azure_reg_url);

						// set headers
						httpPost.addHeader(AZURE_SUBSCRIPTION_KEY_NAME, azure_subscription_key);
						httpPost.addHeader(AZURE_AUTHORIZATION_NAME, AZURE_AUTHORIZATION_BEARER_WITH_SPACE + bearerToken);
						httpPost.setHeader(CAFConstants.CONTENT_TYPE, CAFConstants.APPLICATION_JSON + "; charset=UTF-8");

						// set json body
						StringEntity stringEntity = new StringEntity(post.toString(), ContentType.APPLICATION_JSON.withCharset(StandardCharsets.UTF_8));
						httpPost.setEntity(stringEntity);

						httpClient.execute(httpPost, response -> {
							if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
								BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
								AzureNewUserResponse newUserJsonResponse = new Gson().fromJson(reader, AzureNewUserResponse.class);

								String errorCode = newUserJsonResponse.getErrorCode();
								if (!StringUtils.isEmpty(errorCode)) {
									errorMessages.add(errorCode);
									errorMessages.add(newUserJsonResponse.getMessage());
								} else {
									// set id
									returnResponse.setId(newUserJsonResponse.getId());

									// set p
									returnResponse.setPassword(newUserJsonResponse.getPassword());

									// set status
									returnResponse.setStatus("success");
								}

								returnResponse.setMessage(newUserJsonResponse.getMessage());
							}

							else {
								errorMessages.add(String.valueOf(response.getStatusLine().getStatusCode()));
								errorMessages.add(response.getStatusLine().getReasonPhrase());
							}
							return response;
						});
					}

				} catch (IOException e) {
					logger.error("An error occurred posting to Azure creating a new user", e);
					errorMessages.add(e.getMessage());
				}
			}
		}

		logErrorMessages(errorMessages);

		returnResponse.setErrorMessages(errorMessages);

		return returnResponse;
	}

	@Override
	public AzureDeleteTOTPResponse resetOTP(String email, TenantUtils.Tenant tenant) {
		AzureDeleteTOTPResponse returnObject = new AzureDeleteTOTPResponse();

		OAuthAzureRegistrationSettingsConfig regConfig = TenantUtils.GetTenantRegConfig(tenant, regConfigs);

		if (null != regConfig) {
			AtomicReference<String> bearerToken = getBearerToken(regConfig);

			if (bearerToken.get().isEmpty()) {
				errorMessages.add("Bearer token is null or empty");
			} else {

				// new user registration
				String azure_token_client_id = regConfig.getClient_id();
				String azure_reg_url = regConfig.getReg_url();
				String azure_subscription_key = regConfig.getReg_sub_key();
				String json_body_application_name = regConfig.getReg_app_name();

				// construct the submission body payload
				JsonObject post = new JsonObject();
				post.addProperty(CAFConstants.APPLICATION_NAME, json_body_application_name);
				post.addProperty(JSON_BODY_APPLICATION_ID_NAME, azure_token_client_id);
				post.addProperty(JSON_BODY_USERTYPE_NAME, JSON_BODY_USERTYPE_VALUE);
				post.addProperty(JSON_BODY_REQUESTTYPE_NAME, CAFConstants.DELETE_TOTP);

				JsonObject postDetails = new JsonObject();
				postDetails.addProperty(CAFConstants.OID, email);
				postDetails.addProperty(CAFConstants.ENABLE, false);
				post.add(JSON_BODY_DETAILS_OBJECTNAME, postDetails);

				// post to Azure to create account, using retrieved bearer token
				try (CloseableHttpClient httpClient = getHttpClient(regConfig)) {

					HttpPost httpPost = new HttpPost(azure_reg_url);

					// set headers
					httpPost.addHeader(AZURE_SUBSCRIPTION_KEY_NAME, azure_subscription_key);
					httpPost.addHeader(AZURE_AUTHORIZATION_NAME, AZURE_AUTHORIZATION_BEARER_WITH_SPACE + bearerToken);
					httpPost.setHeader(CAFConstants.CONTENT_TYPE, CAFConstants.APPLICATION_JSON);

					// set json body
					final StringEntity stringEntity = new StringEntity(post.toString(), StandardCharsets.UTF_8);
					httpPost.setEntity(stringEntity);

					if (null != httpClient) {
						httpClient.execute(httpPost, response -> {
							if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {

								BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
								AzureDeleteTOTPResponse azureDeleteTOTPResponse = new Gson().fromJson(reader, AzureDeleteTOTPResponse.class);

								returnObject.setErrorCode(azureDeleteTOTPResponse.getErrorCode());
								returnObject.setMessage(azureDeleteTOTPResponse.getMessage());
								returnObject.setStatus(azureDeleteTOTPResponse.getStatus());
							}

							else {
								errorMessages.add(String.valueOf(response.getStatusLine().getStatusCode()));
								errorMessages.add(response.getStatusLine().getReasonPhrase());
							}

							return response;
						});
					}
				} catch (IOException e) {
					logger.error("An error occurred posting to Azure creating a new user", e);
					errorMessages.add(e.getMessage());
				}
			}
		}

		logErrorMessages(errorMessages);

		returnObject.setErrorMessages(errorMessages);

		return returnObject;
	}

	private CloseableHttpClient getHttpClient(OAuthAzureRegistrationSettingsConfig regConfig) {
		boolean isNonProd = regConfig.getReg_url().toLowerCase().contains("stg");

		if (regConfig.isMtls_enabled()) {
			return createMTLSHttpClient(regConfig, isNonProd);
		}
		else if (isNonProd) {
			return createNONPRODONLYhttpClient(isNonProd);
		}
		else {
			return HttpClients.createDefault();
		}
	}

	private CloseableHttpClient createMTLSHttpClient(OAuthAzureRegistrationSettingsConfig regConfig, boolean isNonProd) {
		final String PKCS12 = "PKCS12";
		final String TLSv13 = "TLSv1.3";

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {
			Resource resCert = serviceResourceResolver.getResource(regConfig.getMtls_cert_path());
			if (null != resCert) {
				Asset asset = resCert.adaptTo(Asset.class);
				if (null != asset) {
					Rendition originalRendition = asset.getRendition(DamConstants.ORIGINAL_FILE);
					if (null != originalRendition) {
						String pfx_p = regConfig.getMtls_p();

						KeyStore keyStore = KeyStore.getInstance(PKCS12);
						try (InputStream is = originalRendition.adaptTo(InputStream.class)) {
							keyStore.load(is, pfx_p.toCharArray());
						}

						KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
						kmf.init(keyStore, pfx_p.toCharArray());

						SSLContext sslContext = SSLContexts.custom().build();
						sslContext.init(kmf.getKeyManagers(), isNonProd ? getNONPRODONLYtm(isNonProd) : null, null);

						return HttpClientBuilder.create()
								.setSSLSocketFactory(new SSLConnectionSocketFactory(sslContext,
										new String[]{TLSv13}, null,
										SSLConnectionSocketFactory.getDefaultHostnameVerifier()))
								.build();
					}
				}
			}
		} catch (KeyStoreException | IOException | NoSuchAlgorithmException |
				 CertificateException | UnrecoverableKeyException | KeyManagementException e) {
			logger.error("cannot get mTLS cert", e);
		}

		return null;
	}

	private CloseableHttpClient createNONPRODONLYhttpClient(boolean isNonProd) {

		if (!isNonProd) {
			logger.error("cannot leverage createNONPRODONLYhttpClient when not in NONPROD");
		}
		else {
			try {
				// Initialize an SSLContext to use our TrustManager
				SSLContext sslContext = SSLContext.getInstance("TLS");
				sslContext.init(null, getNONPRODONLYtm(isNonProd), new java.security.SecureRandom());

				// Create an SSLConnectionSocketFactory that uses our SSLContext and disables hostname verification
				SSLConnectionSocketFactory sslSocketFactory = new SSLConnectionSocketFactory(
						sslContext,
						NoopHostnameVerifier.INSTANCE);

				return HttpClients.custom()
						.setSSLSocketFactory(sslSocketFactory)
						.build();

			} catch (NoSuchAlgorithmException | KeyManagementException e) {
				logger.error("cannot create custom nonprod client", e);
			}

			logger.error("cannot create custom nonprod client");
		}

		return null;
	}

	private TrustManager[] getNONPRODONLYtm(boolean isNonProd) {

		if (!isNonProd) {
			logger.error("cannot leverage getNONPRODONLYtm when not in NONPROD");
			return null;
		} else {
			logger.warn("using NONPROD httpclient trust manager for B2C user registration, which bypasses the SSL validation of the B2C registration host cert. To be used only when the cert chain cannot be validated, in non-prod only.");
			return new TrustManager[]{
					new X509TrustManager() {
						@Override
						public void checkClientTrusted(X509Certificate[] chain, String authType) {
							// No validation for client certificates
						}

						@Override
						public void checkServerTrusted(X509Certificate[] chain, String authType) {
							// No validation for server certificates
						}

						@Override
						public X509Certificate[] getAcceptedIssuers() {
							return new X509Certificate[0];
						}
					}
			};
		}
	}

	// Helper method to check for double byte characters
	private boolean containsDoubleByte(String input) {
		if (input == null) {
			return false;
		}
		for (int i = 0; i < input.length(); i++) {
			if (input.charAt(i) > 255) {  // Characters above 255 are considered double byte
				return true;
			}
		}
		return false;
	}

	private void logErrorMessages(Collection<String> errorMessages) {
		if (null != errorMessages && !errorMessages.isEmpty()) {
			StringBuilder errors = new StringBuilder();
			for (String errorMessage : errorMessages) {
				if (!StringUtils.isEmpty(errorMessage)) {
					errors.append(" | ");
				}
				errors.append(errorMessage);
			}

			logger.error(errors.toString());
		}
	}
}
