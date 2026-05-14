package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.commons.Externalizer;
import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.ReplicationOptions;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.EmailSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureNewUserResponse;
import com.nbc.ubd.caf.core.services.AzureRegistrationService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.mail.Email;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicReference;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Publish user and add to Azure B2C" })
public class RegistrationPublishUser implements WorkflowProcess {

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient Replicator replicator;

	@Reference
	private transient EmailSettingsConfig emailSettingsConfig;

	@Reference
	private transient AzureRegistrationService azureRegistrationService;

	@Reference
	private MessageGatewayService messageGatewayService;

	@Reference
	private transient Externalizer externalizer;

	// new user request body specific request variables

	@Override
	public void execute(WorkItem item, WorkflowSession wfsession, MetaDataMap args) throws WorkflowException {

		logger.info("-------User Registration account activation------");

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

			Logger logger = LoggerFactory.getLogger(this.getClass());
			logger.debug("Inside doPost() of NewUserRegistrationForm");

			AtomicReference<String> responseMessage = new AtomicReference<>("");

			MetaDataMap map = item.getWorkflowData().getMetaDataMap();
			String email = map.get(CAFConstants.EMAIL, String.class);
			String site = map.get(CAFConstants.REG_INPUT_SITE, String.class);

			Collection<String> errorMessages = new ArrayList<>();
			if (email.isEmpty()) {
				errorMessages.add("Email address not provided.");
			}
			if (!CAFUtils.isValidEmailAddress(email)) {
				errorMessages.add("Email address not in valid format.");
			}

			if (!errorMessages.isEmpty()) {
				logger.error(errorMessages.toString());
				throw new WorkflowException(errorMessages.toString());
			} else {

				TenantUtils.Tenant tenant = TenantUtils.GetTenant(site);

				try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

					// get first and last name from workitem, then from user account if available
					String firstname = map.get(CAFConstants.REG_INPUT_FIRSTNAME, String.class);
					String lastname = map.get(CAFConstants.REG_INPUT_LASTNAME, String.class);
					UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
					if (null != userManager) {
						String aemUserId = TenantUtils.GetUserIdFromEmail(email, site);
						User user = (User)userManager.getAuthorizable(aemUserId);
						if (null != user) {
							if (user.hasProperty(CAFConstants.PROFILE_FIRSTNAME)) {
								Value[] firstnameValue = user.getProperty(CAFConstants.PROFILE_FIRSTNAME);
								firstname = firstnameValue[0].getString();
							}
							if (user.hasProperty(CAFConstants.PROFILE_LASTNAME)) {
								Value[] lastnameValue = user.getProperty(CAFConstants.PROFILE_LASTNAME);
								lastname = lastnameValue[0].getString();
							}
						}
					}

					AzureNewUserResponse newUserResponse = azureRegistrationService.createUser(email, firstname, lastname, tenant);

					errorMessages = newUserResponse.getErrorMessages();
					if (null != errorMessages && !errorMessages.isEmpty()) {
						logger.error("registration failure: error messages from create new user request: {}", errorMessages);
						throw new WorkflowException(errorMessages.toString());
					}

					else {
						logger.debug("registration success: {}", newUserResponse.getMessage());

						/* ***************************** */
						/* set azure id and publish the user in AEM */
						/* ***************************** */
						replicateUser(newUserResponse.getId(), email, site, serviceResourceResolver);


						/* ***************************** */
						/* Email password to user */
						/* ***************************** */
						if (emailSettingsConfig.isSend_registration_emails()) {
							emailPasswordToNewUser(email, firstname, newUserResponse.getPassword(), site, serviceResourceResolver);
						}
					}
				} catch (RepositoryException e) {
                    logger.error("error creating user", e);
                }
            }
		}
	}

	private void emailPasswordToNewUser(String strEmail, String firstname, String p, String site, ResourceResolver resourceResolver) {

		logger.debug("-----Email Service Initiated------");

		String fromAddress = "";
		StringBuilder htmlMsg = new StringBuilder();

		String hostname_url = externalizer.publishLink(resourceResolver, "/");

		if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)) {
			htmlMsg = CAFUtils.getEmailHeader();

			if (!hostname_url.startsWith("https://publish-") && !hostname_url.startsWith("http://localhost")) {
				hostname_url = CAFConstants.HOSTNAME_URL_PROD_CAF + "/";
			}

			// opening text
			htmlMsg.append("<div class=\"text\">Hello ").append(firstname).append(", your Creative Asset Factory account is ready. Your username is ");
			htmlMsg.append(strEmail);
			htmlMsg.append(". To establish your password, click the link below, enter your email address, click Continue, and then click \"Forgot your password?\" ");
			htmlMsg.append("to complete the password reset process. <br />&nbsp;<br /><a href=\"");
			htmlMsg.append(hostname_url).append("conf/caf/services/redirect-oauth");
			htmlMsg.append("\">Click here</a> to log into CAF.");
			htmlMsg.append("</div>");
		}
		else if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
			fromAddress = CAFConstants.FROM_ADDRESS_ULH;
			htmlMsg = CAFUtils.getEmailHeader_ULH();

			if (!hostname_url.startsWith("https://publish-") && !hostname_url.startsWith("http://localhost")) {
				hostname_url = CAFConstants.HOSTNAME_URL_PROD_ULH + "/";
			}

			// opening text
			htmlMsg.append("<div class=\"text\">Hello ").append(firstname).append(", your Universal Licensee Hub account is ready. Your username is ");
			htmlMsg.append(strEmail);
			htmlMsg.append(". To establish your password, click the link below, enter your email address, click Continue, and then click \"Forgot your password?\" ");
			htmlMsg.append("to complete the password reset process. <br />&nbsp;<br /><a href=\"");
			htmlMsg.append(hostname_url).append("conf/caf/services/redirect-oauth?" + CAFConstants.USER_SITE_VALUE_ULH);
			htmlMsg.append("\">Click here</a> to log into ULH.");
			htmlMsg.append("</div>");
		}

		htmlMsg.append("</body></html>");

		try {
			HtmlEmail email = new HtmlEmail();
			email.setCharset(StandardCharsets.UTF_8.name());

			// add any environment admins
			//email = CAFUtils.addAdminAddressesFromConfig(email, emailSettingsConfig);

			email.addTo(strEmail);

			email.setSubject(site.toUpperCase() + " Account Registration Complete");
			email.setMsg(htmlMsg.toString());

			if (StringUtils.isNotEmpty(fromAddress)) {
				email.setFrom(fromAddress);
			}

			MessageGateway<Email> messageGateway;
			messageGateway = messageGatewayService.getGateway(Email.class);
			messageGateway.send(email);

			logger.info("email sent successfully to new user");
		} catch (EmailException e) {
			logger.error("email sending error", e);
		}
	}

	private void replicateUser(String azure_id, String email, String site, ResourceResolver serviceResourceResolver) {
		try {

			String userId = TenantUtils.GetUserIdFromEmail(email, site);

			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			Authorizable user = userManager.getAuthorizable(userId);
			String userNodePath = user.getPath();

			Session session = serviceResourceResolver.adaptTo(Session.class);

			// set azure id on user node
			ValueFactory valueFactory = session.getValueFactory();
			Value azure_idValue = valueFactory.createValue(azure_id, PropertyType.STRING);
			user.setProperty(CAFConstants.PROFILE_AZURE_ID, azure_idValue);

			// set last modified
			Node userNode;
			if (session.nodeExists(userNodePath)) {
				userNode = session.getNode(userNodePath);
				if (null != userNode) {
					CAFUtils.addLastModifiedBy(session, userNode);
				}
			}

			// ensure membership in caf_default group
			// commented while resolving CAF_DEFAULT issues. CAF_DEFAULT being considered for being removed completely.
			/*
			Group cafDefaultGroup = (Group) userManager.getAuthorizable(CAFConstants.CAF_DEFAULT_GROUP_ID);
			boolean replicateCAFDefaultGroup = false;
			if (null != cafDefaultGroup && !CAFUtils.UserAndGroupUtils.alternativeRecursiveIsMember(cafDefaultGroup, user.getID())) { // !cafDefaultGroup.isMember(user)) {
				cafDefaultGroup.addMember(user);
				replicateCAFDefaultGroup = true;
			}
			 */
			session.refresh(true);
			session.save();

			ReplicationOptions options = new ReplicationOptions();
			options.setSynchronous(false);
			replicator.replicate(session, ReplicationActionType.ACTIVATE, userNodePath, options);

			// commented while resolving CAF_DEFAULT issues. CAF_DEFAULT being considered for being removed completely.
			/*
			if (replicateCAFDefaultGroup) {
				replicator.replicate(session, ReplicationActionType.ACTIVATE, cafDefaultGroup.getPath(), options);
			}
			 */

		} catch (RepositoryException | ReplicationException e) {
			logger.error("error processing", e);
		}
	}
}

