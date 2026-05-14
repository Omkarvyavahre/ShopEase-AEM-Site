package com.nbc.ubd.caf.core.servlets;

import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.Replicator;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.PerfTestConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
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

import javax.jcr.*;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to create and delete test users for performance test purposes",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/perftestusers", methods = HttpConstants.METHOD_POST)
public class PerformanceTestUsersServlet extends SlingAllMethodsServlet {

	@Reference
	private transient PerfTestConfig perfTestConfig;

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient Replicator replicator;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private final String USERNAME_PREFIX = "pt-";

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {

		logger.trace("Inside doPost() of {}", this.getClass());

		JsonObject returnObject = new JsonObject();

		if (!runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
			returnObject.addProperty("error", "not on author");
		}

		else {
			String action = req.getParameter("a");
			String numUsers = req.getParameter("n");

			if (StringUtils.isNotEmpty(action)) {

				ResourceResolver resourceResolver = req.getResourceResolver();
				Session session = resourceResolver.adaptTo(Session.class);
				UserManager userManager = resourceResolver.adaptTo(UserManager.class);

				if (null == session || userManager == null) {
					logger.error("session or userManager == null!");
					return;
				}

				String p = perfTestConfig.getP();

				long numUsersToRun;
				if (StringUtils.isNotEmpty(numUsers)) {
					numUsersToRun = Long.parseLong(numUsers);
				}
				else {
					numUsersToRun = perfTestConfig.getNumber_of_users();
				}

				try {
					for (int i = 1; i <= numUsersToRun; i++) {
						String u = USERNAME_PREFIX + i;
						Authorizable user = userManager.getAuthorizable(u);
						if (action.equals("add")) {
							if (null == user) {
								user = userManager.createUser(u, p);
								//Setting the createdUser profile properties
								ValueFactory valueFactory = session.getValueFactory();
								Value firstNameValue = valueFactory.createValue("Tester", PropertyType.STRING);
								user.setProperty("./profile/givenName", firstNameValue);

								Value lastNameValue = valueFactory.createValue(u, PropertyType.STRING);
								user.setProperty("./profile/familyName", lastNameValue);

								Value emailValue = valueFactory.createValue(u + "-" + perfTestConfig.getEmail_address(), PropertyType.STRING);
								user.setProperty("./profile/email", emailValue);

								Value companyValue = valueFactory.createValue("NBCUNI", PropertyType.STRING);
								user.setProperty("./profile/companyName", companyValue);

								Value contractNumberValue = valueFactory.createValue("N/A", PropertyType.STRING);
								user.setProperty("./profile/contractNumber", contractNumberValue);

								Value jobTitleValue = valueFactory.createValue("Performance Tester", PropertyType.STRING);
								user.setProperty("./profile/jobRole", jobTitleValue);

								Value countryValue = valueFactory.createValue("United States", PropertyType.STRING);
								user.setProperty("./profile/country", countryValue);

								Value phoneValue = valueFactory.createValue("555-555-5555", PropertyType.STRING);
								user.setProperty("./profile/phoneNumber", phoneValue);

								// add user to caf_default, parks, psm and tier 1 default groups
								// commented while resolving CAF_DEFAULT issues. CAF_DEFAULT being considered for being removed completely.
								//addUserToGroup(CAFConstants.CAF_DEFAULT_GROUP_ID, userManager, user);
								addUserToGroup("CAF_DEFAULT_PARKS", userManager, user);
								addUserToGroup("CAF_DEFAULT_PSM", userManager, user);
								addUserToGroup("m__internal_-_tier_1_-_design_program/3d/audio_files_-_download", userManager, user);

								CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable(u, resourceResolver, "activate", replicator);
								returnObject.addProperty(u, "added");
							}
						} else if (action.equals("delete")) {
							if (null != user) {
								CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable(u, resourceResolver, "deactivate", replicator);

								// remove user from caf_default and sso default groups
								removeUserFromGroup(CAFConstants.CAF_DEFAULT_GROUP_ID, userManager, user);
								removeUserFromGroup("CAF_DEFAULT_PARKS", userManager, user);
								removeUserFromGroup("CAF_DEFAULT_PSM", userManager, user);
								removeUserFromGroup("m__internal_-_tier_1_-_design_program/3d/audio_files_-_download", userManager, user);

								user.remove();
								returnObject.addProperty(u, "deleted");
							}
						}

						session.refresh(true);
						session.save();
					}

					// publish default groups
					CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable(CAFConstants.CAF_DEFAULT_GROUP_ID, resourceResolver, "activate", replicator);
					CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable("CAF_DEFAULT_PARKS", resourceResolver, "activate", replicator);
					CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable("CAF_DEFAULT_PSM", resourceResolver, "activate", replicator);
					CAFUtils.UserAndGroupUtils.activateOrDeactivateAuthorizable("m__internal_-_tier_1_-_design_program/3d/audio_files_-_download", resourceResolver, "activate", replicator);

				} catch (RepositoryException | ReplicationException e) {
					logger.error("error with performance test user management", e);
                }
            }
		}

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.setStatus(SlingHttpServletResponse.SC_OK);

		logger.debug("In finally block of doPost()");
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {}", this.getClass());
	}

	private void addUserToGroup(String groupName, UserManager userManager, Authorizable user) throws RepositoryException {
		if (!StringUtils.isEmpty(groupName)) {
			Group group = (Group) userManager.getAuthorizable(groupName);
			if (null != group) {
				group.addMember(user);
			}
		}
	}

	private void removeUserFromGroup(String groupName, UserManager userManager, Authorizable user) throws RepositoryException {
		if (!StringUtils.isEmpty(groupName)) {
			Group group = (Group) userManager.getAuthorizable(groupName);
			if (null != group) {
				group.removeMember(user);
			}
		}
	}
}