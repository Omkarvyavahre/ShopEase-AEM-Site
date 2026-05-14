package com.nbc.ubd.caf.core.servlets;

import com.day.cq.commons.Externalizer;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.Replicator;
import com.day.cq.wcm.api.NameConstants;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nbc.ubd.caf.core.config.AuthorConnectionConfig;
import com.nbc.ubd.caf.core.config.EncryptionConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.*;
import com.nbc.ubd.caf.core.services.AzureRegistrationService;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;
import javax.jcr.query.*;
import javax.servlet.Servlet;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to start a CUG job. Must be in the local administrators group.",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/utils", methods = HttpConstants.METHOD_POST)
public class UtilsServlet extends SlingAllMethodsServlet {

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient Replicator replicator;

	@Reference
	private transient AzureRegistrationService azureRegistrationService;

	@Reference
	private transient CAFPermissionsService cafPermissionsService;

	@Reference
	private transient Externalizer externalizer;

	@Reference
	private transient AuthorConnectionConfig authorConnectionConfig;

	@Reference
	private transient EncryptionConfig encryptionConfig;

	@Reference
	private transient JobManager jobManager;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass().toString());

		String tenant = req.getParameter("tenant");
		String parentGroupName = req.getParameter("parentGroup");
		String path = req.getParameter("path");
		String pathTo = req.getParameter("pathTo");
		String userOrGroupName = req.getParameter("userOrGroup");
		String action = req.getParameter("action");
		String propertyName = req.getParameter("propertyName");
		String email = req.getParameter("email");
		String firstName = req.getParameter("givenName");
		String lastName = req.getParameter("familyName");
		String userid = req.getParameter("userid");
		String groupid = req.getParameter("groupid");
		String jobName = req.getParameter("jobname");

		if (StringUtils.isEmpty(tenant)) {
			tenant = TenantUtils.Tenant.CAF.name();
		}

		if (StringUtils.isEmpty(action)) {
			action = "add";
		}

		if (StringUtils.isEmpty(parentGroupName)) {
			parentGroupName = "";
		}

		if (StringUtils.isEmpty(userOrGroupName)) {
			userOrGroupName = "";
		}

		if (StringUtils.isEmpty(path)) {
			path = "";
		}

		if (StringUtils.isEmpty(propertyName)) {
			propertyName = "";
		}

		JsonObject returnObject = new JsonObject();
		boolean complete = false;

		// run job
		if (StringUtils.isNotEmpty(jobName)) {

			returnObject.addProperty("status", "success");

			Map<String, Object> message = new HashMap<>();

			if (jobName.equalsIgnoreCase("assets")) {
				jobManager.addJob(CAFConstants.TOPIC_UPDATE_ASSETS_METADATA_IN_AZURE, message);
			}
			else if (jobName.equalsIgnoreCase("users")) {
				jobManager.addJob(CAFConstants.TOPIC_UPDATE_UG_IN_AZURE, message);
			}

			complete = true;
		}

		if (!complete) {
			// admin tools page - azure management
			if (action.equalsIgnoreCase("azure-create-account")) {
				returnObject = createAzureAccount(tenant, email, firstName, lastName, false, req);
			} else if (action.equalsIgnoreCase("azure-create-account-ulh")) {
				returnObject = createAzureAccount(TenantUtils.Tenant.ULH.name(), email, firstName, lastName, false, req);
			} else if (action.equalsIgnoreCase("azure-reset-mfa")) {
				returnObject = createAzureAccount(tenant, email, firstName, lastName, true, req);
			} else if (action.equalsIgnoreCase("azure-reset-mfa-ulh")) {
				returnObject = createAzureAccount(TenantUtils.Tenant.ULH.name(), email, firstName, lastName, true, req);
			}

			// admin tools page - folder management
			else if (action.equalsIgnoreCase("path-downloads")) {
				returnObject = getDownloadsForPathAsJson(path, req);
			} else if (action.equalsIgnoreCase("path-permissions-author")) {
				returnObject = getPermissionsForPathAsJsonLocal(path, req);
			} else if (action.equalsIgnoreCase("path-permissions-publish")) {
				if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
					returnObject = getPermissionsForPathAsJsonPublish(path, req);
				} else {
					returnObject = getPermissionsForPathAsJsonLocal(path, req);
				}
			}

			// admin tools page - user management
			else if (action.equalsIgnoreCase("user-downloads")) {
				returnObject = getDownloadsForUserAsJson(userid, req);
			} else if (action.equalsIgnoreCase("user-permissions-author")) {
				returnObject = getPermissionsForUserAsJsonLocal(userid, req);
			} else if (action.equalsIgnoreCase("user-permissions-publish")) {
				if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
					returnObject = getPermissionsForUserAsJsonPublish(userid, req);
				} else {
					returnObject = getPermissionsForUserAsJsonLocal(userid, req);
				}
			} else if (action.equalsIgnoreCase("user-groups-author")) {
				returnObject = getUserGroupsAsJsonLocal(userid, req);
			} else if (action.equalsIgnoreCase("user-groups-publish")) {
				if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
					returnObject = getUserGroupsAsJsonPublish(userid, req);
				} else {
					returnObject = getUserGroupsAsJsonLocal(userid, req);
				}
			} else if (action.equalsIgnoreCase("user-get-encrypted-id")) {
				returnObject = getEncryptedUserId(userid, encryptionConfig);
			}

			// admin tools page - group management
			else if (action.equalsIgnoreCase("group-members-author")) {
				returnObject = getGroupMembersAsJsonLocal(groupid);
			} else if (action.equalsIgnoreCase("group-members-publish")) {
				if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
					returnObject = getGroupMemberssAsJsonPublish(groupid, req);
				} else {
					returnObject = getGroupMembersAsJsonLocal(groupid);
				}
			} else {
				if (null == pathTo) {
					returnObject = returnToServlet(path, parentGroupName, action, userOrGroupName, propertyName);
				} else {
					returnObject = returnToServlet(path, pathTo, parentGroupName, action, userOrGroupName, propertyName);
				}
			}
		}

		// return
		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.getWriter().write(null == returnObject ? "{}" : returnObject.toString());

		logger.trace("End of doPost() {} servlet {}", this.getClass(), returnObject);
	}

	private JsonObject createAzureAccount(String tenant, String emailAddress, String firstname, String lastname, boolean doOTPReset, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		boolean success = false;

		UserManager userManager = req.getResourceResolver().adaptTo(UserManager.class);
		if (null != userManager) {

			try {
				Authorizable auth = userManager.getAuthorizable(emailAddress);

				if (null == auth) {
					returnObject.addProperty("msg", "User " + emailAddress + " does not exist in AEM. Add to AEM first.");
				}
				else {

					if (StringUtils.isEmpty(firstname)) {
						String firstnameProperty = CAFConstants.PROFILE_FIRSTNAME;
						if (auth.hasProperty(firstnameProperty)) {
							Value[] firstnameValue = auth.getProperty(firstnameProperty);
							firstname = firstnameValue[0].getString();
						}
					}

					if (StringUtils.isEmpty(lastname)) {
						String lastnameProperty = CAFConstants.PROFILE_LASTNAME;
						if (auth.hasProperty(lastnameProperty)) {
							Value[] lastnameValue = auth.getProperty(lastnameProperty);
							lastname = lastnameValue[0].getString();
						}
					}

					TenantUtils.Tenant eTenant = tenant.equalsIgnoreCase(TenantUtils.Tenant.CAF.name()) ? TenantUtils.Tenant.CAF : TenantUtils.Tenant.ULH;

					if (!doOTPReset) {
						// get user id from Azure
						AzureNewUserResponse newUserResponse = azureRegistrationService.createUser(emailAddress, firstname, lastname, eTenant);
						success = newUserResponse.getStatus().equalsIgnoreCase("success");
						returnObject.addProperty("msg", newUserResponse.getMessage());
					}
					else {
						// call Azure delete otp
						AzureDeleteTOTPResponse azureDeleteTOTPResponse = azureRegistrationService.resetOTP(emailAddress, eTenant);
						success = !azureDeleteTOTPResponse.getStatus().equalsIgnoreCase("failed");
						returnObject.addProperty("msg", azureDeleteTOTPResponse.getMessage());
					}

				}
			} catch (RepositoryException e) {
				logger.error("error", e);
			}
		}

		returnObject.addProperty("success", success);

		return returnObject;
	}

	private JsonObject getDownloadsForPathAsJson(String path, SlingHttpServletRequest req) {

		if (!StringUtils.isEmpty(path) && !path.startsWith("/")) {
			path = "/" + path;
		}

		// start date
		String startDateString = req.getParameter("startdate");
		String startDateClause = "";
		if (!StringUtils.isEmpty(startDateString)) {
			String[] parts = startDateString.split("/");
			startDateClause = " AND [cq:time] >= cast('" + parts[2] + "-" + parts[0] + "-" + parts[1] + "T00:00:00.000-07:00' as date)";
		}

		// end date
		String endDateString = req.getParameter("enddate");
		String endDateClause = "";
		if (!StringUtils.isEmpty(endDateString)) {
			String[] parts = endDateString.split("/");
			endDateClause = " AND [cq:time] <= cast('" + parts[2] + "-" + parts[0] + "-" + parts[1] + "T23:59:59.999-07:00' as date)";
		}

		String queryString = "SELECT [cq:category],[cq:path],[cq:time],[cq:type],[cq:userid] FROM [cq:AuditEvent] "
				+ "WHERE ISDESCENDANTNODE('/var/audit/com.day.cq.dam" + path.replaceAll("'", "''") + "') "
				+ "AND "
				+ "[cq:type] in('DOWNLOADED', 'ASSET_DOWNLOADED')"
				+ startDateClause
				+ endDateClause;

		logger.debug(CAFConstants.LOG_PREFIX_PROGRESS + "Folder query String {}", queryString);

		JsonObject returnObject = getDownloadsUtil(queryString, req);

		return returnObject;
	}

	private JsonObject getPermissionsForPathAsJsonLocal(String path, SlingHttpServletRequest req) {

		JsonObject returnObject = null;

		if (!StringUtils.isEmpty(path) && !path.startsWith("/")) {
			path = "/" + path;
		}

		try {
			returnObject = cafPermissionsService.getAppliedGroupsOnFolder(path, req.getResourceResolver());
		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getPermissionsForPathAsJsonPublish(String path, SlingHttpServletRequest req) {

		JsonObject returnObject = new JsonObject();

		if (!StringUtils.isEmpty(path) && !path.startsWith("/")) {
			path = "/" + path;
		}

		String authString = authorConnectionConfig.getAuthor_servlet_u() + CAFConstants.COLON + authorConnectionConfig.getAuthor_servlet_p();
		String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
			String servletUrlOnPublish = externalizer.publishLink(req.getResourceResolver(), "/") + CAFConstants.UTIL_SERVLET_SUFFIX;

			HttpPost httpPost = new HttpPost(servletUrlOnPublish);
			httpPost.setHeader(CAFConstants.AUTHORIZATION, CAFConstants.BASIC_WITH_SPACE + encodedString);

			List<NameValuePair> urlParameters = new ArrayList<>();
			urlParameters = CAFUtils.addParams(urlParameters, "action", "path-permissions-publish");
			urlParameters = CAFUtils.addParams(urlParameters, "path", path);

			httpPost.setEntity(new UrlEncodedFormEntity(urlParameters));

			httpClient.execute(httpPost, response -> {
				if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
					BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
					UtilsFolderCugs cugs = new Gson().fromJson(reader, UtilsFolderCugs.class);

					Gson gson = new Gson();
					String json = gson.toJson(cugs.getCugs());
					returnObject.add("cugs", JsonParser.parseString(json));

				} else {
					returnObject.addProperty(CAFConstants.MSG, response.getStatusLine().getReasonPhrase());
				}
				return response;
			});
		} catch (IOException | RuntimeException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getDownloadsForUserAsJson(String userId, SlingHttpServletRequest req) {

		// start date
		String startDateString = req.getParameter("startdate");
		String startDateClause = "";
		if (!StringUtils.isEmpty(startDateString)) {
			String[] parts = startDateString.split("/");
			startDateClause = " AND [cq:time] >= cast('" + parts[2] + "-" + parts[0] + "-" + parts[1] + "T00:00:00.000-07:00' as date)";
		}

		// end date
		String endDateString = req.getParameter("enddate");
		String endDateClause = "";
		if (!StringUtils.isEmpty(endDateString)) {
			String[] parts = endDateString.split("/");
			endDateClause = " AND [cq:time] <= cast('" + parts[2] + "-" + parts[0] + "-" + parts[1] + "T23:59:59.999-07:00' as date)";
		}

		String queryString = "SELECT [cq:category],[cq:path],[cq:time],[cq:type],[cq:userid] FROM [cq:AuditEvent] "
				+ "WHERE ISDESCENDANTNODE('/var/audit/com.day.cq.dam/content/dam/caf/en') "
				+ "AND "
				+ "[cq:userid] = '" + userId + "'"
				+ startDateClause
				+ endDateClause;

		logger.debug(CAFConstants.LOG_PREFIX_PROGRESS + "User query String {}", queryString);

		JsonObject returnObject = getDownloadsUtil(queryString, req);

		return returnObject;
	}

	private JsonObject getDownloadsUtil(String queryString, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		RowIterator auditRows = null;

		try {
			Session session = req.getResourceResolver().adaptTo(Session.class);
			assert session != null;

			QueryManager queryManager = session.getWorkspace().getQueryManager();
			Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
			QueryResult result = query.execute();
			auditRows = result.getRows();

			if (!auditRows.hasNext()) {
				// no downloads
			} else {
				Gson gson = new Gson();
				List<AuditEntry> auditEntries = new ArrayList<>();
				while (auditRows.hasNext()) {
					Row row = (Row) auditRows.next();
					AuditEntry auditEntry = new AuditEntry();
					auditEntry.setCategory(row.getValue("cq:category").getString());

					String _path = row.getValue("cq:path").getString();
					auditEntry.setPath(_path.replace("/content/dam/caf/en/", ""));

					auditEntry.setTime(row.getValue("cq:time").getString());
					auditEntry.setType(row.getValue("cq:type").getString());
					auditEntry.setUserId(row.getValue("cq:userid").getString());

					auditEntries.add(auditEntry);
				}

				String json = gson.toJson(auditEntries);
				returnObject.add("hits", JsonParser.parseString(json));
			}

		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getPermissionsForUserAsJsonLocal(String userId, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			Session session = req.getResourceResolver().adaptTo(Session.class);
			assert session != null;

			List<String> paths = new ArrayList<>();
			paths.add("/content/dam/caf/en");

			Map<String, HashSet<String>> pathsMap = cafPermissionsService.getAllowedPaths(req, paths, userId, false, serviceResourceResolver, false, false);

			// allowed paths
			JsonArray allowedPaths = new JsonArray();
			for (String path : pathsMap.get(NameConstants.PN_ALLOWED_PATHS)) {
				JsonObject pathObject = new JsonObject();
				pathObject.addProperty("path", path);
				allowedPaths.add(pathObject);
			}
			returnObject.add(NameConstants.PN_ALLOWED_PATHS, allowedPaths);

			// excluded paths
			JsonArray excludedPaths = new JsonArray();
			for (String path : pathsMap.get("excludedPaths")) {
				JsonObject pathObject = new JsonObject();
				pathObject.addProperty("path", path);
				excludedPaths.add(pathObject);
			}
			returnObject.add("excludedPaths", excludedPaths);

		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getPermissionsForUserAsJsonPublish(String userId, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		String authString = authorConnectionConfig.getAuthor_servlet_u() + CAFConstants.COLON + authorConnectionConfig.getAuthor_servlet_p();
		String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
			String servletUrlOnPublish = externalizer.publishLink(req.getResourceResolver(), "/") + CAFConstants.UTIL_SERVLET_SUFFIX;

			HttpPost httpPost = new HttpPost(servletUrlOnPublish);
			httpPost.setHeader(CAFConstants.AUTHORIZATION, CAFConstants.BASIC_WITH_SPACE + encodedString);

			List<NameValuePair> urlParameters = new ArrayList<>();
			urlParameters = CAFUtils.addParams(urlParameters, "action", "user-permissions-publish");
			urlParameters = CAFUtils.addParams(urlParameters, "userid", userId);

			httpPost.setEntity(new UrlEncodedFormEntity(urlParameters));

			httpClient.execute(httpPost, response -> {
				if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
					BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
					UtilsUserPaths paths = new Gson().fromJson(reader, UtilsUserPaths.class);

					Gson gson = new Gson();
					String json = gson.toJson(paths.getAllowedPaths());
					returnObject.add(NameConstants.PN_ALLOWED_PATHS, JsonParser.parseString(json));
					json = gson.toJson(paths.getExcludedPaths());
					returnObject.add("excludedPaths", JsonParser.parseString(json));

				} else {
					returnObject.addProperty(CAFConstants.MSG, response.getStatusLine().getReasonPhrase());
				}
				return response;
			});
		} catch (IOException | RuntimeException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getUserGroupsAsJsonLocal(String userId, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			Session session = req.getResourceResolver().adaptTo(Session.class);
			assert session != null;

			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			assert userManager != null;

			Authorizable authorizable = userManager.getAuthorizable(userId);
			assert authorizable != null;

			Map<String, String> groupsMap = cafPermissionsService.getRecursiveGroupIdsAndDisplayNames(authorizable, false);
			assert groupsMap != null;

			// allowed paths
			JsonArray userGroups = new JsonArray();
			for (Map.Entry<String, String> entry : groupsMap.entrySet()) {
				JsonObject groupObject = new JsonObject();
				groupObject.addProperty("groupId", entry.getKey());
				groupObject.addProperty("groupName", entry.getValue());
				userGroups.add(groupObject);
			}
			returnObject.add("groupsUserIsIn", userGroups);
		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getUserGroupsAsJsonPublish(String userId, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		String authString = authorConnectionConfig.getAuthor_servlet_u() + CAFConstants.COLON + authorConnectionConfig.getAuthor_servlet_p();
		String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
			String servletUrlOnPublish = externalizer.publishLink(req.getResourceResolver(), "/") + CAFConstants.UTIL_SERVLET_SUFFIX;

			HttpPost httpPost = new HttpPost(servletUrlOnPublish);
			httpPost.setHeader(CAFConstants.AUTHORIZATION, CAFConstants.BASIC_WITH_SPACE + encodedString);

			List<NameValuePair> urlParameters = new ArrayList<>();
			urlParameters = CAFUtils.addParams(urlParameters, "action", "user-groups-publish");
			urlParameters = CAFUtils.addParams(urlParameters, "userid", userId);

			httpPost.setEntity(new UrlEncodedFormEntity(urlParameters));

			httpClient.execute(httpPost, response -> {
				if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
					BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
					UtilsGroups groups = new Gson().fromJson(reader, UtilsGroups.class);

					Gson gson = new Gson();
					String json = gson.toJson(groups.getGroupsUserIsIn());
					returnObject.add("groupsUserIsIn", JsonParser.parseString(json));

				} else {
					returnObject.addProperty(CAFConstants.MSG, response.getStatusLine().getReasonPhrase());
				}
				return response;
			});
		} catch (IOException | RuntimeException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getEncryptedUserId(String id, EncryptionConfig encryptionConfig) {
		JsonObject returnObject = new JsonObject();

		if (StringUtils.isEmpty(id)) {
			returnObject.addProperty("error", "id is empty");
		}
		else {
			String encryptedId = CAFUtils.EncryptionUtil.hashWithSHA256(id, encryptionConfig);
			if (StringUtils.isEmpty(encryptedId)) {
				returnObject.addProperty("error", "cannot retrieve encrypted value");
			}
			else {
				returnObject.addProperty("success", encryptedId);
			}
		}

		return returnObject;
	}

	private JsonObject getGroupMembersAsJsonLocal(String groupId) {
		JsonObject returnObject = new JsonObject();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			if (null != userManager) {

				Authorizable authorizable = userManager.getAuthorizable(groupId);
				if (null != authorizable) {

					List<String> membersList = CAFUtils.UserAndGroupUtils.recursivelyListGroupMembers((Group) authorizable);
					JsonArray membersArray = new JsonArray();

					for (String member : membersList) {
						JsonObject jUser = new JsonObject();
						jUser.addProperty("userid", member);
						Authorizable user = userManager.getAuthorizable(member);
						if (null != user) {
							if (user.hasProperty(CAFConstants.PROFILE_FIRSTNAME)) {
								String firstName = user.getProperty(CAFConstants.PROFILE_FIRSTNAME)[0].getString();
								jUser.addProperty("firstname", firstName);
							}
							if (user.hasProperty(CAFConstants.PROFILE_LASTNAME)) {
								String lastName = user.getProperty(CAFConstants.PROFILE_LASTNAME)[0].getString();
								jUser.addProperty("lastname", lastName);
							}
							if (user.hasProperty(CAFConstants.PROFILE_COMPANYNAME)) {
								String companyName = user.getProperty(CAFConstants.PROFILE_COMPANYNAME)[0].getString();
								jUser.addProperty("companyname", companyName);
							}
							if (user.hasProperty(CAFConstants.PROFILE_COUNTRY)) {
								String country = user.getProperty(CAFConstants.PROFILE_COUNTRY)[0].getString();
								jUser.addProperty("country", country);
							}
						}

						membersArray.add(jUser);
					}

					returnObject.add("members", membersArray);
				}
			}
		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject getGroupMemberssAsJsonPublish(String groupId, SlingHttpServletRequest req) {
		JsonObject returnObject = new JsonObject();

		String authString = authorConnectionConfig.getAuthor_servlet_u() + CAFConstants.COLON + authorConnectionConfig.getAuthor_servlet_p();
		String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
			String servletUrlOnPublish = externalizer.publishLink(req.getResourceResolver(), "/") + CAFConstants.UTIL_SERVLET_SUFFIX;

			HttpPost httpPost = new HttpPost(servletUrlOnPublish);
			httpPost.setHeader(CAFConstants.AUTHORIZATION, CAFConstants.BASIC_WITH_SPACE + encodedString);

			List<NameValuePair> urlParameters = new ArrayList<>();
			urlParameters = CAFUtils.addParams(urlParameters, "action", "group-members-publish");
			urlParameters = CAFUtils.addParams(urlParameters, "groupid", groupId);

			httpPost.setEntity(new UrlEncodedFormEntity(urlParameters));

			httpClient.execute(httpPost, response -> {
				if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
					BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
					UtilsUsers members = new Gson().fromJson(reader, UtilsUsers.class);

					Gson gson = new Gson();
					String json = gson.toJson(members.getMembers());
					returnObject.add("members", JsonParser.parseString(json));

				} else {
					returnObject.addProperty(CAFConstants.MSG, response.getStatusLine().getReasonPhrase());
				}
				return response;
			});
		} catch (IOException | RuntimeException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	private JsonObject returnToServlet(String path, String parentGroupName, String action, String userOrGroupName, String propertyName) {
		return returnToServlet(path, null, parentGroupName, action, userOrGroupName, propertyName);
	}

	private JsonObject returnToServlet(String path, String pathTo, String parentGroupName, String action, String userOrGroupName, String propertyName) {
		JsonObject returnObject = new JsonObject();
		String response = "";

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			if (null != userManager) {

				Authorizable authorizable = null;

				if (null != action) {

					if (!action.equalsIgnoreCase("deleteProperty")) {
						authorizable = userManager.getAuthorizable(userOrGroupName);

						if (null == authorizable) {
							logger.info("{} not found as an authorizable", userOrGroupName);

							returnObject.addProperty("error", "user or group not found");
							return returnObject;
						}

					}
					logger.info("Job is for path {}, cugName {}, action {}, child {}", path, parentGroupName, action, userOrGroupName);

					boolean isAuthor = runModesConfig.getRunModes().contains(CAFConstants.AUTHOR);

					if (action.equalsIgnoreCase("activate")
							|| action.equalsIgnoreCase("deactivate")) {
						response = CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable(userOrGroupName, serviceResourceResolver, action, replicator);
					} else if (action.equalsIgnoreCase("add")
							|| action.equalsIgnoreCase("remove")) {
						response = CAFUtils.UserAndGroupUtils.addremoveCUGonPropertyFolder(path, parentGroupName, serviceResourceResolver, (action.equalsIgnoreCase("add")), isAuthor, replicator);

					} else if (action.equalsIgnoreCase("removeAll")) {
						response = CAFUtils.UserAndGroupUtils.addremoveCUGonPropertyFolder(path, parentGroupName, serviceResourceResolver, false, isAuthor, replicator, true);

					} else if (action.equalsIgnoreCase("adduser")) {
						response = CAFUtils.UserAndGroupUtils.addUserOrGroupToGroup(userOrGroupName, parentGroupName, serviceResourceResolver, isAuthor, replicator);

					} else if (action.equalsIgnoreCase("removeuser")) {
						response = CAFUtils.UserAndGroupUtils.removeUserOrGroupFromGroup(userOrGroupName, parentGroupName, serviceResourceResolver, isAuthor, replicator);

					} else if (action.equalsIgnoreCase("cleancugs")) {
						response = CAFUtils.UserAndGroupUtils.removeUserOrGroupFromGroup(userOrGroupName, parentGroupName, serviceResourceResolver, isAuthor, replicator);

					} else if (action.equalsIgnoreCase("delete")) {
						response = CAFUtils.UserAndGroupUtils.deleteUserOrGroup(userOrGroupName, serviceResourceResolver, isAuthor, replicator);

					} else if (action.equalsIgnoreCase("deleteNode")) {
						response = CAFUtils.UserAndGroupUtils.deleteNode(path, serviceResourceResolver, isAuthor, replicator);

					} else if (action.equalsIgnoreCase("moveNode") && null != pathTo) {
						response = CAFUtils.UserAndGroupUtils.moveNode(path, pathTo, serviceResourceResolver, isAuthor, replicator);

					} else if (action.equalsIgnoreCase("deleteProperty")) {
						response = CAFUtils.UserAndGroupUtils.deleteProperty(path, propertyName, serviceResourceResolver, isAuthor, replicator);

					} else {
						if (action.equalsIgnoreCase("listgroups")) {

							List<String> groupsList = CAFUtils.UserAndGroupUtils.recursivelyListGroups(authorizable);
							logger.info("groups list for {}: {}", userOrGroupName, groupsList);
							JsonArray groupsArray = new Gson().toJsonTree(groupsList).getAsJsonArray();
							returnObject.add("groups", groupsArray);
							response = "array results provided";

						} else if (action.equalsIgnoreCase("listmembers")) {

							List<String> membersList = CAFUtils.UserAndGroupUtils.recursivelyListGroupMembers((Group) authorizable);
							logger.info("members list for {}: {}", userOrGroupName, membersList);
							JsonArray membersArray = new Gson().toJsonTree(membersList).getAsJsonArray();
							returnObject.add("members", membersArray);
							response = "array results provided";

						}
					}
				}
			}

		} catch (RepositoryException | ReplicationException e) {
			response = "error processing servlet. action " + action + " path " + path + " cugName " + parentGroupName + " child " + userOrGroupName;
			logger.error(response, e);
		}

		returnObject.addProperty("responseMsg", response);

		JsonObject jInput = new JsonObject();
		jInput.addProperty("tenant", "caf");
		jInput.addProperty("action", action);
		jInput.addProperty("parentGroup", parentGroupName);
		jInput.addProperty("path", path);
		jInput.addProperty("userOrGroup", userOrGroupName);
		returnObject.add("input", jInput);

		return returnObject;
	}

}