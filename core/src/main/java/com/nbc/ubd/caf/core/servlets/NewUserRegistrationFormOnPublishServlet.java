package com.nbc.ubd.caf.core.servlets;

import com.day.cq.commons.Externalizer;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nbc.ubd.caf.core.config.AuthorConnectionConfig;
import com.nbc.ubd.caf.core.config.DomainConfig;
import com.nbc.ubd.caf.core.config.RegistrationServletConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.HttpStatus;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to accept anonymous user registrations and send to author",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/pubregisternewuser", methods = HttpConstants.METHOD_POST)
public class NewUserRegistrationFormOnPublishServlet extends SlingAllMethodsServlet {

	@Reference
	private transient Externalizer externalizer;

	@Reference
	private transient AuthorConnectionConfig authorConnectionConfig;

	@Reference
	private transient RegistrationServletConfig registrationServletConfig;

	@Reference
	private transient List<DomainConfig> domainConfigs;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private static final String recaptchaSiteUrl = "https://www.google.com/recaptcha/api/siteverify";

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass().toString());

		JsonObject returnObject = new JsonObject();
		String errorMsg = "Error processing your request. Please try again and contact support if the problem persists.";

		String servletUrlOnAuthor;

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.OAUTH_SERVICE_USER)) {

			servletUrlOnAuthor = externalizer.authorLink(serviceResourceResolver, "/") + CAFConstants.USER_REGISTRATION_AUTHOR_SERVLET_SUFFIX;

			req.setCharacterEncoding(UTF_8.name());

			String email = req.getParameter(CAFConstants.EMAIL);
			String site = req.getParameter(CAFConstants.REG_INPUT_SITE);

			boolean recaptchaEnabled = false;
			DomainConfig domainConfig = TenantUtils.GetTenantDomainConfigFromURI(req.getRequestURI(), req.getRequestURI() + (StringUtils.isNotEmpty(req.getQueryString()) ? "?" + req.getQueryString() : ""), domainConfigs, req);
			if (null != domainConfig) {
				recaptchaEnabled = domainConfig.isRecaptcha_enable();
			}

			boolean recaptchaValid = !recaptchaEnabled;
			if (recaptchaEnabled) {
				String recaptchaResponse = req.getParameter("recaptchaToken");
				if (StringUtils.isNotEmpty(recaptchaResponse)) {
					String recaptchaApiKey = domainConfig.getRecaptcha_api_key();

					if (isRecaptchaTokenValid(recaptchaResponse, recaptchaApiKey)) {
						recaptchaValid = true;
					} else {
						returnObject.addProperty(CAFConstants.MSG, "recaptcha invalid");
						resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
					}
				}
			}

			if (!recaptchaValid) {
				returnObject.addProperty(CAFConstants.MSG, "captcha not validated via api");
				resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
			}
			else {
				if (null == email || !CAFUtils.patternMatches(email, CAFConstants.REGEX_EMAIL)) {
					returnObject.addProperty(CAFConstants.MSG, "email not in correct format");
					resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
				} else {
					//Getting UserManager from ResourceResolver
					UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

					boolean proceed = true;
					// check if user exists
					try {
						User user = (User) userManager.getAuthorizable(TenantUtils.GetUserIdFromEmail(email, site));
						if (null != user) {
							logger.error("user already exists in a published state. Node path: " + user.getPath());
							returnObject.addProperty(CAFConstants.MSG, CAFConstants.ERROR_0002_REG_EMAIL_ADDRESS_EXISTS_ON_PUBLISH_MESSAGE);
							proceed = false;
						}
					} catch (RepositoryException e) {
						proceed = false;
						logger.error("An error occurred checking if user exists", e);
						returnObject.addProperty(CAFConstants.MSG, errorMsg);
						resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
					}

					if (proceed) {
						// get Base64 of username/password and send as basic auth header
						String authString = authorConnectionConfig.getAuthor_servlet_u() + CAFConstants.COLON + authorConnectionConfig.getAuthor_servlet_p();
						String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

						try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
							HttpPost httpPost = new HttpPost(servletUrlOnAuthor);
							httpPost.setHeader(CAFConstants.AUTHORIZATION, CAFConstants.BASIC_WITH_SPACE + encodedString);

							List<NameValuePair> urlParameters = new ArrayList<>();
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.EMAIL, email);
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_FIRSTNAME, req.getParameter(CAFConstants.REG_INPUT_FIRSTNAME));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_LASTNAME, req.getParameter(CAFConstants.REG_INPUT_LASTNAME));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_COMPANY, req.getParameter(CAFConstants.REG_INPUT_COMPANY));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_CONTRACT_NUMBER, req.getParameter(CAFConstants.REG_INPUT_CONTRACT_NUMBER));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_JOB_TITLE, req.getParameter(CAFConstants.REG_INPUT_JOB_TITLE));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_PHONE, req.getParameter(CAFConstants.REG_INPUT_PHONE));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_COUNTRY, req.getParameter(CAFConstants.REG_INPUT_COUNTRY));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_HOSTNAME, req.getParameter(CAFConstants.REG_INPUT_HOSTNAME));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_NOEMAIL, req.getParameter(CAFConstants.REG_INPUT_NOEMAIL));
							urlParameters = CAFUtils.addParams(urlParameters, CAFConstants.REG_INPUT_SITE, site);

							httpPost.setEntity(new UrlEncodedFormEntity(urlParameters, UTF_8));
							httpPost.setHeader("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");

							List<NameValuePair> finalUrlParameters = urlParameters;
							JsonObject logObject = new JsonObject();
							httpClient.execute(httpPost, response -> {
								if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
									returnObject.addProperty(CAFConstants.MSG, "success");
									resp.setStatus(HttpStatus.SC_OK);
								} else {
									Iterator<NameValuePair> it = finalUrlParameters.iterator(); {
										while (it.hasNext()) {
											NameValuePair pair = it.next();
											logObject.addProperty(pair.getName(), pair.getValue());
										}
									}
									logger.error("error submitting request:" + new Gson().toJson(logObject));
									returnObject.addProperty(CAFConstants.MSG, response.getStatusLine().getReasonPhrase());
								}
								return response;
							});
						} catch (IOException | RuntimeException e) {
							logger.error("An error occurred posting to author creating a new user registration node", e);
							returnObject.addProperty(CAFConstants.MSG, errorMsg);
							resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
						}
					}
				}
			}
		}

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(UTF_8.name());
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {}", this.getClass());
	}

	private boolean isRecaptchaTokenValid(String token, String apiKey) throws IOException {
		boolean isValid = false;
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost httpPost = new HttpPost(recaptchaSiteUrl);
            List<NameValuePair> params = new ArrayList<>(2);
            params.add(new BasicNameValuePair("secret", apiKey));
            params.add(new BasicNameValuePair("response", token));
            httpPost.setEntity(new UrlEncodedFormEntity(params, UTF_8));
            HttpResponse httpResponse = httpClient.execute(httpPost);
            HttpEntity entity = httpResponse.getEntity();
            if (entity != null) {
                InputStream inputStream = entity.getContent();
                String captchaResponse = getStringFromInputStream(inputStream);
                JsonObject jsonObject = JsonParser.parseString(captchaResponse).getAsJsonObject();
                logger.debug("Captcha Response : {}", jsonObject);
                if (jsonObject.get("success").getAsBoolean()) {
                    isValid = true;
                }
            }
            return isValid;
        } catch (IOException e) {
            logger.error("Servlet Exception {}", e.getLocalizedMessage());
        }
		return Boolean.FALSE;
	}

	private String getStringFromInputStream(InputStream is) {
		StringBuilder sb = new StringBuilder();
		String line;
		try (BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
			while ((line = br.readLine()) != null) {
				sb.append(line);
			}
		} catch (IOException e) {
			logger.error("Exception {}", e.getLocalizedMessage());
		} finally {
			IOUtils.closeQuietly();
		}
		return sb.toString();
	}
}