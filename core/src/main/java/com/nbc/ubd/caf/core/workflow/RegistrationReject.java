package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.mail.Email;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.nio.charset.StandardCharsets;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Reject Registration Request" })
public class RegistrationReject implements WorkflowProcess {
	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient MessageGatewayService messageGatewayService;

	@Override
	public void execute(WorkItem item, WorkflowSession wfsession, MetaDataMap args) throws WorkflowException {
		logger.info("-------User Registration request rejection------");

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

			//Getting ResourceResolver and Session using System Users
			try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

				//Fetching all User Details from Servlet Parameter
				MetaDataMap wfMap = item.getWorkflowData().getMetaDataMap();

				String email = wfMap.get(CAFConstants.EMAIL, String.class);
				String firstname = wfMap.get(CAFConstants.REG_INPUT_FIRSTNAME, String.class);

				String comments = null;
				String site = null;
				MetaDataMap itemMap = item.getMetaDataMap();
				if (null != itemMap) {
					comments = itemMap.get(CAFConstants.WORKFLOW_COMMENT_FIELD, String.class);
					site = itemMap.get(CAFConstants.REG_INPUT_SITE, String.class);
				}

				boolean hasChanges = false;

				Session session = serviceResourceResolver.adaptTo(Session.class);
				if (null != session) {
					//Getting UserManager from ResourceResolver
					UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
					if (null != userManager) {
						Authorizable auth = userManager.getAuthorizable(TenantUtils.GetUserIdFromEmail(email, site));
						if (null != auth) {
							hasChanges = true;
							session.removeItem(auth.getPath());

							logger.info("User successfully deleted with ID : {}", auth.getID());
						}
					}

					String ugcNodePath = CAFUtils.getUserRegistrationUGCNode(email, site, session);
					if (!StringUtils.isEmpty(ugcNodePath)) {
						hasChanges = true;
						session.removeItem(ugcNodePath);
					}

					if (hasChanges) {
						session.refresh(true);
						session.save();

						logger.info("User UGC registration node successfully deleted with path : {}", ugcNodePath);

					} else {
						logger.info("Nothing to delete for email {}", email);
					}

					// send email
					sendEmailToUser(email, firstname, comments, site);
				}
			} catch (RepositoryException ex) {
				logger.error("error creating shell account", ex);
			}
		}
	}

	private void sendEmailToUser(String emailAddress, String firstname, String comments, String site) {

		if (StringUtils.isEmpty(emailAddress) || StringUtils.isEmpty(site)) {
			logger.error("Email address or site is empty");
			return;
		}

		if (StringUtils.isEmpty(firstname)) {
			firstname = "";
		}

		if (StringUtils.isEmpty(comments)) {
			comments = "";
		}

		String fromAddress = "";
		StringBuilder htmlMsg = new StringBuilder();

		if (StringUtils.isEmpty(site) || site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)) {
			htmlMsg = CAFUtils.getEmailHeader();
			// opening text
			htmlMsg.append("<p>Hello ").append(firstname).append(", ");
			htmlMsg.append("thank you for requesting access to CAF. At this time, your account is not approved and this request is closed.</p>");

			if (!StringUtils.isEmpty(comments)) {
				htmlMsg.append("<p>The following comments were added during the review of your request: ");
				htmlMsg.append(comments).append("</p>");
			}

			htmlMsg.append("<p>If additional information is needed, please contact support. ");

			htmlMsg.append("The support email address is: <a href=\"mailto:nbcuni.pdsupport@nbcuni.com\">nbcuni.pdsupport@nbcuni.com</a>.</p>");

			htmlMsg.append("</div>");

		}

		else if (StringUtils.isNotEmpty(site) && site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
			fromAddress = CAFConstants.FROM_ADDRESS_ULH;

			htmlMsg = CAFUtils.getEmailHeader_ULH();
			// opening text
			htmlMsg.append("<p>Hello ").append(firstname).append(", ");
			htmlMsg.append("thank you for requesting access to theUniversal Licensee Hub. At this time, your account is not approved and this request is closed.</p>");

			if (!StringUtils.isEmpty(comments)) {
				htmlMsg.append("<p>The following comments were added during the review of your request: ");
				htmlMsg.append(comments).append("</p>");
			}

			htmlMsg.append("<p>If additional information is needed, please contact support. ");

			htmlMsg.append("The support email address is: <a href=\"mailto:nbcuni.pdsupport@nbcuni.com\">nbcuni.pdsupport@nbcuni.com</a>.</p>");

			htmlMsg.append("</div>");

		}

		htmlMsg.append("</body></html>");

		HtmlEmail email = new HtmlEmail();
		email.setCharset(StandardCharsets.UTF_8.name());

		try {
			email.addTo(emailAddress);
			email.setSubject(site.toUpperCase() + " Account Registration Not Approved");
			email.setMsg(htmlMsg.toString());

			if (StringUtils.isNotEmpty(fromAddress)) {
				email.setFrom(fromAddress);
			}

			MessageGateway<Email> messageGateway;
			messageGateway = messageGatewayService.getGateway(Email.class);
			messageGateway.send(email);

			logger.info("End user email sent successfully");
		} catch (EmailException e) {
			logger.error("End user email sending error", e);
		}
	}

}
