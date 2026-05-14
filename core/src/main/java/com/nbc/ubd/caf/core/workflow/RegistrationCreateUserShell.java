package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.adobe.internal.util.UUID;
import com.nbc.ubd.caf.core.config.OAuthAzureRegistrationSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.oak.spi.security.principal.PrincipalImpl;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.util.List;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Create Shell Account for Registered User" })
public class RegistrationCreateUserShell implements WorkflowProcess {
	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient List<OAuthAzureRegistrationSettingsConfig> oauthConfigs;

	@Override
	public void execute(WorkItem item, WorkflowSession wfsession, MetaDataMap args) throws WorkflowException {
		logger.info("-------User Registration shell account creation------");

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

			//Getting ResourceResolver and Session using System Users
			try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

				//Fetching all User Details from Servlet Parameter
				MetaDataMap map = item.getWorkflowData().getMetaDataMap();

				String email = map.get(CAFConstants.EMAIL, String.class);
				String firstname = map.get(CAFConstants.REG_INPUT_FIRSTNAME, String.class);
				String lastname = map.get(CAFConstants.REG_INPUT_LASTNAME, String.class);
				String company = map.get(CAFConstants.REG_INPUT_COMPANY, String.class);
				String contractNumber = map.get(CAFConstants.REG_INPUT_CONTRACT_NUMBER, String.class);
				String jobtitle = map.get(CAFConstants.REG_INPUT_JOB_TITLE, String.class);
				String country = map.get(CAFConstants.REG_INPUT_COUNTRY, String.class);
				String phone = map.get(CAFConstants.REG_INPUT_PHONE, String.class);
				String site = map.get(CAFConstants.REG_INPUT_SITE, String.class);

				Session session = serviceResourceResolver.adaptTo(Session.class);

				//Getting UserManager from ResourceResolver
				UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

				//Creation of a new user with userID
				User createdUser;

				TenantUtils.Tenant tenant = TenantUtils.GetTenant(site);
				OAuthAzureRegistrationSettingsConfig oauthConfig = TenantUtils.GetTenantRegConfig(tenant, oauthConfigs);

				// if not CAF, set user id prefix
				String userId = TenantUtils.GetUserIdFromEmail(email, site);

				// get intermediate path for non-CAF
				String intermediatePath = CAFConstants.OAUTH_USERS_ADDED_VIA_REGISTRATION_WORKFLOW_INTERMEDIATEPATH;
				if (!tenant.name().equalsIgnoreCase(TenantUtils.Tenant.CAF.name())) {
					intermediatePath += CAFConstants.BACKSLASH + site.toLowerCase();
				}

				if (null == userManager.getAuthorizable(userId)) {

					intermediatePath = CAFUtils.getRandomIntermediatePath(intermediatePath);
					PrincipalImpl p = new PrincipalImpl(userId);
					createdUser = userManager.createUser(userId, UUID.createUUID(), p, intermediatePath);

					//Setting the createdUser profile properties
					ValueFactory valueFactory = session.getValueFactory();
					Value firstNameValue = valueFactory.createValue(firstname, PropertyType.STRING);
					createdUser.setProperty("./profile/givenName", firstNameValue);

					Value lastNameValue = valueFactory.createValue(lastname, PropertyType.STRING);
					createdUser.setProperty("./profile/familyName", lastNameValue);

					Value emailValue = valueFactory.createValue(email, PropertyType.STRING);
					createdUser.setProperty("./profile/email", emailValue);

					Value companyValue = valueFactory.createValue(company, PropertyType.STRING);
					createdUser.setProperty("./profile/companyName", companyValue);

					Value contractNumberValue = valueFactory.createValue(contractNumber, PropertyType.STRING);
					createdUser.setProperty("./profile/contractNumber", contractNumberValue);

					Value jobTitleValue = valueFactory.createValue(jobtitle, PropertyType.STRING);
					createdUser.setProperty("./profile/jobRole", jobTitleValue);

					Value countryValue = valueFactory.createValue(country, PropertyType.STRING);
					createdUser.setProperty("./profile/country", countryValue);

					Value phoneValue = valueFactory.createValue(phone, PropertyType.STRING);
					createdUser.setProperty("./profile/phoneNumber", phoneValue);

					Value siteValue = valueFactory.createValue(site, PropertyType.STRING);
					createdUser.setProperty("./profile/site", siteValue);

					// set default group
					if (null != oauthConfig) {
						// get and set default group for oauth users
						String defaultGroupName = oauthConfig.getOauth_default_group();
						if (!StringUtils.isEmpty(defaultGroupName)) {
							Group defaultGroup = (Group) userManager.getAuthorizable(defaultGroupName);
							if (null != defaultGroup) {
								defaultGroup.addMember(createdUser);
							}
						}
					}

					session.refresh(true);
					session.save();

					logger.info("User successfully created with ID : {}", createdUser.getID());
				} else {
					logger.info("User already exists.");
				}
			} catch (RepositoryException ex) {
				logger.error("error creating shell account", ex);
			}
		}
	}
}
