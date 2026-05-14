package com.nbc.ubd.caf.core.servlets;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to get email address of current user",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/currentuser", methods = HttpConstants.METHOD_GET, extensions = "json")
public class GetCurrentUserServlet extends SlingSafeMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doGet(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {

		logger.trace("Inside doGet() of {}", this.getClass().toString());

		JsonObject returnObject = new JsonObject();

		Session session = req.getResourceResolver().adaptTo(Session.class);
		UserManager userManager = req.getResourceResolver().adaptTo(UserManager.class);

		if (null != session && null != userManager) {
			String userId = session.getUserID();
			String home = "";
			JsonArray groups = new JsonArray();
			String email = "";
			String firstname = "";
			String lastname = "";
			String ssoUid = "";
			String azureId = "";

			try {
				Authorizable user = userManager.getAuthorizable(userId);

				home = user.getPath();

				// get groups
				groups = getGroups(groups, user.memberOf());

				Value[] valFirstName = user.getProperty(CAFConstants.PROFILE_FIRSTNAME);
				Value[] valLastName = user.getProperty(CAFConstants.PROFILE_LASTNAME);
				Value[] valEmail = user.getProperty(CAFConstants.PROFILE_EMAIL);
				Value[] valSsoUid = user.getProperty(CAFConstants.PROFILE_SSO_UID);
				Value[] valAzureId = user.getProperty(CAFConstants.PROFILE_AZURE_ID);

				if (null != valFirstName)
					firstname = valFirstName[0].getString();

				if (null != valLastName)
					lastname = valLastName[0].getString();

				if (null == valEmail) {
					email = userId;
				} else {
					email = valEmail[0].getString();
				}

				if (null != valSsoUid)
					ssoUid = valSsoUid[0].getString();

				if (null != valAzureId)
					azureId = valAzureId[0].getString();
			} catch (RepositoryException e) {
				email = userId;
			}

			String displayName = "";
			if (!StringUtils.isEmpty(firstname))
				displayName = firstname;
			if (!StringUtils.isEmpty(firstname) && !StringUtils.isEmpty(lastname)) {
				displayName += " ";
			}
			displayName += lastname;

			returnObject.addProperty("authorizableId", userId);
			returnObject.addProperty("home", home);
			returnObject.add("groups", groups);
			returnObject.addProperty("email", email);
			returnObject.addProperty("firstname", firstname);
			returnObject.addProperty("lastname", lastname);
			returnObject.addProperty("displayname", displayName);
			returnObject.addProperty("ssoUid", ssoUid);
			returnObject.addProperty("azureId", azureId);
		}

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.setStatus(SlingHttpServletResponse.SC_OK);

		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doGet() {}", this.getClass());
	}

	private JsonArray getGroups(JsonArray groups, Iterator<Group> iteratorGroups) throws RepositoryException {
		if (null != iteratorGroups) {
			while (iteratorGroups.hasNext()) {
				Group group = iteratorGroups.next();
				String groupName = group.getPrincipal().getName();
				JsonReader reader = new JsonReader(new StringReader(groupName));
				reader.setLenient(true);
				try {
					JsonElement groupNameElement = JsonParser.parseReader(reader);
					if (!groups.contains(groupNameElement)) {
						groups.add(groupName);
					}
				}
				catch (JsonSyntaxException e) {
					logger.warn("error reading group info for group {}", groupName);
				}
				// recurse
				groups = getGroups(groups, group.memberOf());
			}
		}
		return groups;
	}

}