package com.nbc.ubd.caf.core.servlets;

import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.commons.jcr.JcrUtil;
import com.day.cq.mailer.MailingException;
import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.day.cq.workflow.WorkflowException;
import com.day.cq.workflow.WorkflowService;
import com.day.cq.workflow.WorkflowSession;
import com.day.cq.workflow.exec.WorkItem;
import com.day.cq.workflow.exec.Workflow;
import com.day.cq.workflow.exec.WorkflowData;
import com.day.cq.workflow.metadata.MetaDataMap;
import com.day.cq.workflow.model.WorkflowModel;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.EmailSettingsConfig;
import com.nbc.ubd.caf.core.config.RegistrationServletConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.TimeZones;
import org.apache.commons.mail.Email;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.http.HttpStatus;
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

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.servlet.Servlet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.UUID;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to accept registrations and start the review workflow",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/authorregisternewuser", methods = HttpConstants.METHOD_POST)
public class NewUserRegistrationFormOnAuthorServlet extends SlingAllMethodsServlet {

	@Reference
	private transient WorkflowService workflowService;

	@Reference
	private transient EmailSettingsConfig emailSettingsConfig;

	@Reference
	private transient MessageGatewayService messageGatewayService;

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient RegistrationServletConfig registrationServletConfig;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private static final String REGISTRATION_NODES_PATH = "/content/usergenerated/registrations/";
	private static final String CAF_REG_WORKFLOW_VAR_PATH = "/var/workflow/models/user-registration-request";
	private static final String ULH_REG_WORKFLOW_VAR_PATH = "/var/workflow/models/ulh-user-registration-request";

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException, RuntimeException {

		logger.trace("Inside doPost() of {}", this.getClass().toString());

		JsonObject returnObject = new JsonObject();
		int rcode;
		String statusMessage = "";

		if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
			rcode = SlingHttpServletResponse.SC_BAD_REQUEST;
			statusMessage = "not in author mode";
		} else {

			try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

				Session session = serviceResourceResolver.adaptTo(Session.class);

				UUID uuid = UUID.randomUUID();

				req.setCharacterEncoding(StandardCharsets.UTF_8.name());

				String email = req.getParameter(CAFConstants.EMAIL);
				String site = req.getParameter(CAFConstants.REG_INPUT_SITE);

				if (null == email || !CAFUtils.patternMatches(email, CAFConstants.REGEX_EMAIL)) {
					returnObject.addProperty(CAFConstants.MSG, "email not in correct format");
					rcode = HttpStatus.SC_INTERNAL_SERVER_ERROR;
				} else {
					// check if a node exists for this user already
					String nodePath = CAFUtils.getUserRegistrationUGCNode(email, site, session);

					if (!StringUtils.isEmpty(nodePath)) {
						logger.error("node exists for this user, at node " + nodePath);
						rcode = HttpStatus.SC_INTERNAL_SERVER_ERROR;
						statusMessage = CAFConstants.ERROR_0001_REG_EMAIL_ADDRESS_EXISTS_ON_AUTHOR_MESSAGE;
					} else {
						String firstname = req.getParameter(CAFConstants.REG_INPUT_FIRSTNAME);
						String lastname = req.getParameter(CAFConstants.REG_INPUT_LASTNAME);
						String company = req.getParameter(CAFConstants.REG_INPUT_COMPANY);
						String contractnumber = req.getParameter(CAFConstants.REG_INPUT_CONTRACT_NUMBER);
						String jobtitle = req.getParameter(CAFConstants.REG_INPUT_JOB_TITLE);
						String country = req.getParameter(CAFConstants.REG_INPUT_COUNTRY);
						String phone = req.getParameter(CAFConstants.REG_INPUT_PHONE);
						String hostname = req.getParameter(CAFConstants.REG_INPUT_HOSTNAME);
						String noemail = req.getParameter(CAFConstants.REG_INPUT_NOEMAIL);

						Node node = JcrUtil.createPath(REGISTRATION_NODES_PATH + uuid, JcrConstants.NT_UNSTRUCTURED, session);
						node.setProperty(CAFConstants.REG_INPUT_SITE, site.toUpperCase());
						node.setProperty(CAFConstants.EMAIL, email);
						node.setProperty(CAFConstants.REG_INPUT_FIRSTNAME, firstname);
						node.setProperty(CAFConstants.REG_INPUT_LASTNAME, lastname);
						node.setProperty(CAFConstants.REG_INPUT_COMPANY, company);
						node.setProperty(CAFConstants.REG_INPUT_CONTRACT_NUMBER, contractnumber);
						node.setProperty(CAFConstants.REG_INPUT_JOB_TITLE, jobtitle);
						node.setProperty(CAFConstants.REG_INPUT_COUNTRY, country);
						node.setProperty(CAFConstants.REG_INPUT_PHONE, phone);
						node.setProperty(CAFConstants.REG_INPUT_HOSTNAME, hostname);

						Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone(TimeZones.GMT_ID));
						node.setProperty(JcrConstants.JCR_CREATED, calendar);

						session.refresh(true);
						session.save();

						WorkflowSession wfSession = workflowService.getWorkflowSession(session);
						WorkflowModel wfModel = wfSession.getModel(
								site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)
										? CAF_REG_WORKFLOW_VAR_PATH : ULH_REG_WORKFLOW_VAR_PATH);
						WorkflowData wfData = wfSession.newWorkflowData("JCR_PATH", REGISTRATION_NODES_PATH + uuid);
						MetaDataMap metaData = wfData.getMetaDataMap();
						metaData.put(CAFConstants.REG_INPUT_SITE, site.toUpperCase());
						metaData.put(CAFConstants.EMAIL, email);
						metaData.put(CAFConstants.REG_INPUT_FIRSTNAME, firstname);
						metaData.put(CAFConstants.REG_INPUT_LASTNAME, lastname);
						metaData.put(CAFConstants.REG_INPUT_COMPANY, company);
						metaData.put(CAFConstants.REG_INPUT_CONTRACT_NUMBER, contractnumber);
						metaData.put(CAFConstants.REG_INPUT_JOB_TITLE, jobtitle);
						metaData.put(CAFConstants.REG_INPUT_COUNTRY, country);
						metaData.put(CAFConstants.REG_INPUT_PHONE, phone);
						metaData.put(CAFConstants.REG_INPUT_HOSTNAME, hostname);
						Workflow runningworkflow = wfSession.startWorkflow(wfModel, wfData, metaData);

						WorkItem workItem = runningworkflow.getWorkItems().get(0);
						String historyPath = (String) workItem.getMetaDataMap().get("historyEntryPath");

						final String username = (String) req.getAttribute("org.osgi.service.http.authentication.remote.user");
						// set username
						Node historyNode = session.getNode(historyPath);
						historyNode.setProperty("user", username);

						// set comment
						Node historyMetadataNode = session.getNode(historyPath + "/workItem/metaData");
						historyMetadataNode.setProperty("comment",
								"site: " + site + "; "
								+ "email: " + email + "; "
								+ "firstName: " + firstname + "; "
								+ "lastName: " + lastname + "; "
								+ "company: " + company + "; "
								+ "contractNumber: " + contractnumber + "; "
								+ "jobTitle: " + jobtitle + "; "
								+ "country: " + country + "; "
								+ "phone: " + phone);

						session.refresh(true);
						session.save();


						if (emailSettingsConfig.isSend_registration_emails()) {
							if (StringUtils.isEmpty(noemail) || !noemail.equalsIgnoreCase("true")) {

								sendEmailToAdmins(hostname, email, firstname, lastname, company, contractnumber, jobtitle, country, phone, site);

								// email end user
								sendEmailToUser(email, firstname, site);
							}
						}

						rcode = SlingHttpServletResponse.SC_OK;
						statusMessage = "success";
					}
				}
			} catch (WorkflowException | RepositoryException e) {
				rcode = SlingHttpServletResponse.SC_BAD_REQUEST;
				statusMessage = e.getMessage();
			}
		}

		returnObject.addProperty("statusMessage", statusMessage);

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.setStatus(rcode);
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {}", this.getClass());
	}

	private void sendEmailToAdmins(String hostname, String enduserEmailAddress, String firstname, String lastname, String company, String contractnumber, String jobtitle, String country, String phone, String site) {

		String fromAddress = "";
		StringBuilder htmlMsg = new StringBuilder();
		String env = "";

		if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)) {
			htmlMsg = CAFUtils.getEmailHeader();
			if (!StringUtils.isEmpty(hostname)) {
				if (CAFConstants.HOSTNAME_URL_PROD_CAF.contains(hostname)) {
					env = "Prod ";
				} else {
					env = "NON-PROD ";
				}
			}
		} else if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
			htmlMsg = CAFUtils.getEmailHeader_ULH();
			if (!StringUtils.isEmpty(hostname)) {
				if (CAFConstants.HOSTNAME_URL_PROD_ULH.contains(hostname)) {
					env = "Prod ";
				} else {
					env = "NON-PROD ";
				}
			}
		}

		// opening text
		htmlMsg.append("<div class=\"text\">New ").append(env).append(site.toUpperCase()).append(" User Registration request. ");
		htmlMsg.append("The information below has been received and requires your review. ");
		htmlMsg.append("Please review this request in the ").append(env).append(" AEM tasks inbox.</div>");

		// data table
		htmlMsg.append("<table>");
		htmlMsg.append("<tr><th>Field:</th><th>Value:</th></tr>");
		htmlMsg.append("<tr><td>Site:</td><td>").append(site.toUpperCase()).append("</td></tr>");
		htmlMsg.append("<tr><td>Email Address:</td><td>").append(enduserEmailAddress).append("</td></tr>");
		htmlMsg.append("<tr><td>First Name:</td><td>").append(firstname).append("</td></tr>");
		htmlMsg.append("<tr><td>Last Name:</td><td>").append(lastname).append("</td></tr>");
		htmlMsg.append("<tr><td>Company Name:</td><td>").append(company).append("</td></tr>");
		htmlMsg.append("<tr><td>Contract Number:</td><td>").append(contractnumber).append("</td></tr>");
		htmlMsg.append("<tr><td>Job Title:</td><td>").append(jobtitle).append("</td></tr>");
		htmlMsg.append("<tr><td>Country:</td><td>").append(country).append("</td></tr>");
		htmlMsg.append("<tr><td>Phone:</td><td>").append(phone).append("</td></tr>");

		htmlMsg.append("</table>");
		htmlMsg.append("</body></html>");

		if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
			fromAddress = CAFConstants.FROM_ADDRESS_ULH;
		}

		HtmlEmail email = new HtmlEmail();
		email.setCharset(StandardCharsets.UTF_8.name());

		try {
			email = CAFUtils.addAdminAddressesFromConfig(email, emailSettingsConfig, site);

			if ((null != email.getToAddresses() && !email.getToAddresses().isEmpty())
					|| (null != email.getCcAddresses() && !email.getCcAddresses().isEmpty())
					|| (null != email.getBccAddresses() && !email.getBccAddresses().isEmpty())) {
				email.setSubject("New " + env + " " + site.toUpperCase() + " Account Registration");
				email.setMsg(htmlMsg.toString());

				if (StringUtils.isNotEmpty(fromAddress)) {
					email.setFrom(fromAddress);
				}

				MessageGateway<Email> messageGateway;
				messageGateway = messageGatewayService.getGateway(Email.class);
				messageGateway.send(email);
			}
			logger.info("GAM email sent successfully");
		} catch (EmailException | MailingException e) {
			logger.error("GAM email sending error", e);
		}
	}

	private void sendEmailToUser(String emailAddress, String firstname, String site) {

		String fromAddress = "";
		StringBuilder htmlMsg = new StringBuilder();

		if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)) {
			htmlMsg = CAFUtils.getEmailHeader();

			// opening text
			htmlMsg.append("<p>Welcome to the Universal Products & Experiences Digital Asset system.</p>");

			htmlMsg.append("<p>Our team is reviewing your access request now.</p>");

			htmlMsg.append("<p>Please DO NOT forward your account information, and do not share your account log in. It is for you alone. Should someone else in your company need access, please ask them to register, here:");
			htmlMsg.append("<br /><a href=\"https://creativeassets.nbcuni.com/\">https://creativeassets.nbcuni.com/</a></p>");

			htmlMsg.append("<p>By registering for an asset account, you agree and acknowledge that the assets you receive are Universal’s confidential information and you agree to be bound by the confidentiality restrictions contained in our Partners’ agreements with Universal. The URL for the asset system is: https://creativeassets.nbcuni.com/</p>");

			htmlMsg.append("<p>Should you need assistance with the Assets site after you have registered, you will find How-To documents here: ");
			htmlMsg.append("<a href=\"https://creativeassets.nbcuni.com/content/asset-share-commons/en/help.html\">https://creativeassets.nbcuni.com/content/asset-share-commons/en/help.html</a></p>");

			htmlMsg.append("<p>The support email address is: <a href=\"mailto:nbcuni.pdsupport@nbcuni.com\">nbcuni.pdsupport@nbcuni.com</a></p>");

			htmlMsg.append("<p>Please follow this link to register for our product approvals system and please ONLY register for an account if you will be submitting products for approval: <br />https://nbcuni-pd.mymediabox.com/index.html</p>");

			htmlMsg.append("<p>You will find our Required Stages of Product Development in the following location: <a href=\">https://nbcuni-pd.mymediabox.com/$content$/helpfiles/LicenseeHelp/pdf/UNI-PDD-Required-Stages-111419.pdf\">https://nbcuni-pd.mymediabox.com/$content$/helpfiles/LicenseeHelp/pdf/UNI-PDD-Required-Stages-111419.pdf</a></p>");

			htmlMsg.append("<p>IMPORTANT Product Approvals Registration information: You MUST fill in every required field. If you leave the system without completing the registration, you will not have access. For Agents: If you are an agency working on behalf of one of our Partners, please be sure to include THAT company name so that your account can be linked correctly.</p>");

			htmlMsg.append("<p>Thank you for partnering with Universal Products & Experiences.</p>");

			htmlMsg.append("</div>");

			htmlMsg.append("</body></html>");
		}

		else if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
			fromAddress = CAFConstants.FROM_ADDRESS_ULH;

			htmlMsg = CAFUtils.getEmailHeader_ULH();

			// opening text
			htmlMsg.append("<p>Welcome to the Universal Licensee Hub system.</p>");

			htmlMsg.append("<p>Our team is reviewing your access request now.</p>");

			htmlMsg.append("<p>Thank you for partnering with Universal Products & Experiences.</p>");

			htmlMsg.append("</div>");

			htmlMsg.append("</body></html>");
		}

		HtmlEmail email = new HtmlEmail();
		email.setCharset(StandardCharsets.UTF_8.name());

		try {
			email.addTo(emailAddress);
			email.setSubject(site.toUpperCase() + " Account Registration Request Received");
			email.setMsg(htmlMsg.toString());

			if (StringUtils.isNotEmpty(fromAddress)) {
				email.setFrom(fromAddress);
			}

			MessageGateway<Email> messageGateway;
			messageGateway = messageGatewayService.getGateway(Email.class);
			messageGateway.send(email);

			logger.info("End user email sent successfully");
		} catch (EmailException | MailingException e) {
			logger.error("End user email sending error", e);
		}
	}
}