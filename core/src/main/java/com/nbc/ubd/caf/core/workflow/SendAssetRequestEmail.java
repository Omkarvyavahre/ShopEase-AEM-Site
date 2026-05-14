package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.nbc.ubd.caf.core.config.EmailSettingsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.mail.Email;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Binary;
import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.mail.util.ByteArrayDataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Asset Release Request" })
public class SendAssetRequestEmail implements WorkflowProcess {
	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	MessageGatewayService messageGatewayService;

	@Reference 
	private transient EmailSettingsConfig emailSettingsConfig;
	
	static boolean flag;

	@Override
	public void execute(WorkItem item, WorkflowSession wfsession, MetaDataMap args) throws WorkflowException {
		logger.info("-------Asset Request Release Form-------");
		String paylod[] = item.getWorkflowData().getPayload().toString().split("/");
		String assetRequestFolder = paylod[paylod.length - 2];
		String assetRequestNumber = paylod[paylod.length - 1];
		String pageName = paylod[paylod.length - 3];

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

			InputStream imageStream = null;

			Resource res = serviceResourceResolver.getResource("/content/usergenerated/asset-share-commons/en/" + pageName
					+ "/" + assetRequestFolder + "/" + assetRequestNumber);
			ValueMap property = res.adaptTo(ValueMap.class);
			flag = false;
			if (res.hasChildren()) {
				flag = true;
				Iterator<Resource> ite = res.getChildren().iterator();
				while (ite.hasNext()) {
					Node node = ite.next().adaptTo(Node.class);
					Node node1 = node.getNode(JcrConstants.JCR_TITLE);
					Binary imageBinary = node1.getProperty(JcrConstants.JCR_DATA).getBinary();
					imageStream = imageBinary.getStream();
				}
			}

			Map<String, String> maps = new HashMap<String, String>();
			maps.put("summary", property.get("summary", String.class));
			maps.put("due-date", property.get("due-date", String.class));
			maps.put("character-name", property.get("character-name", String.class));
			maps.put("asset-format", property.get("asset-format", String.class));
			maps.put("company", property.get("company", String.class));
			maps.put("department", property.get("department", String.class));
			maps.put("name", property.get("name", String.class));
			maps.put("email", property.get("email", String.class));
			maps.put("contract-number", property.get("contract-number", String.class));
			maps.put("region", property.get("region", String.class));
			maps.put("propertiesrequested", property.get("propertiesrequested", String.class));
			maps.put("signed-work-for-hire-nda", property.get("signed-work-for-hire-nda", String.class));
			maps.put("access-expiration-date", property.get("access-expiration-date", String.class));
			maps.put("intended-use", property.get("intended-use", String.class));
			maps.put("isbn-upc-number", property.get("isbn-upc-number", String.class));
			maps.put("additional-details-description", property.get("additional-details-description", String.class));
			maps.put("reason-for-access", property.get("reason-for-access", String.class));
			maps.put("request-description", property.get("request-description", String.class));
			maps.put("request-title", property.get("request-title", String.class));
			maps.put("av-file-start-end-timecodes", property.get("av-file-start-end-timecodes", String.class));
			maps.put("do-clips-contain-sound-music", property.get("do-clips-contain-sound-music", String.class));
			maps.put("do-clips-contain-talent-actors", property.get("do-clips-contain-talent-actors", String.class));
			maps.put("description-context-of-usage", property.get("description-context-of-usage", String.class));
			maps.put("additional-ips", property.get("additional-ips", String.class));
			maps.put("clearance-sought", property.get("clearance-sought", String.class));
			maps.put("name-meeting-name-date-for-watermark", property.get("name-meeting-name-date-for-watermark", String.class));
			maps.put("meeting-date", property.get("meeting-date", String.class));
			maps.put("partner-name-account-name", property.get("partner-name-account-name", String.class));
			maps.put("location-or-platform", property.get("location-or-platform", String.class));
			maps.put("number-external-meeting-attendees", property.get("number-external-meeting-attendees", String.class));
			maps.put("security", property.get("security", String.class));
			maps.put("delivery-instructions-and-additional-notes", property.get("delivery-instructions-and-additional-notes", String.class));
			maps.put("reference-file-names", property.get("reference-file-names", String.class));
			maps.put("av-file-start-end-timecodes", property.get("av-file-start-end-timecodes", String.class));
			maps.put("action", property.get("action", String.class));
			maps.put("episode-number", property.get("episode-number", String.class));
			maps.put("intended-use", property.get("intended-use", String.class));
			maps.put("asset-description", property.get("asset-description", String.class));

			sendEmail(maps, imageStream);
		} catch (IOException | RepositoryException e) {
			//	throw new RuntimeException(e);
			logger.error(" Error occurred in execute() {}", ExceptionUtils.getStackTrace(e));
		}
	}

	private void sendEmail(Map<String, String> maps,
						   InputStream imageStream) throws IOException {

		logger.info("-----Email Service Initiated------");

		StringBuilder htmlMsg = CAFUtils.getEmailHeader();

		// opening text
		htmlMsg.append("<div class=\"text\">Your asset request has been submitted. The information below has been received and is under review.</div>");

		// data table
		htmlMsg.append("<table>");
		htmlMsg.append("<tr><th>Field:</th><th>Value:</th></tr>");
		htmlMsg.append("<tr><td>Summary:</td><td>").append(maps.get("summary") != null ? maps.get("summary") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Due Date:</td><td>").append(maps.get("due-date") != null ? maps.get("due-date") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Character Name:</td><td>").append(maps.get("character-name") != null ? maps.get("character-name") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Asset Format:</td><td>").append(maps.get("asset-format") != null ? maps.get("asset-format") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Company:</td><td>").append(maps.get("company") != null ? maps.get("company") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Department:</td><td>").append(maps.get("department") != null ? maps.get("department") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Name:</td><td>").append(maps.get("name") != null ? maps.get("name") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Email:</td><td>").append(maps.get("email") != null ? maps.get("email") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Contract Number:</td><td>").append(maps.get("contract-number") != null ? maps.get("contract-number") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Region:</td><td>").append(maps.get("region") != null ? maps.get("region") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Properties:</td><td>").append(maps.get("propertiesrequested") != null ? maps.get("propertiesrequested") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Signed Work For Hire/NDA:</td><td>").append(maps.get("signed-work-for-hire-nda") != null ? maps.get("signed-work-for-hire-nda") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Access Expiration Date:</td><td>").append(maps.get("access-expiration-date") != null ? maps.get("access-expiration-date") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Intended Use:</td><td>").append(maps.get("intended-use") != null ? maps.get("intended-use") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>ISBN/UPC Number:</td><td>").append(maps.get("isbn-upc-number") != null ? maps.get("isbn-upc-number") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Additional Details Description:</td><td>").append(maps.get("additional-details-description") != null ? maps.get("additional-details-description") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Reason for Access:</td><td>").append(maps.get("reason-for-access") != null ? maps.get("reason-for-access") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Request Description:</td><td>").append(maps.get("request-description") != null ? maps.get("request-description") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Request Title:</td><td>").append(maps.get("request-title") != null ? maps.get("request-title") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>AV File Start/ENd/Timecodes:</td><td>").append(maps.get("av-file-start-end-timecodes") != null ? maps.get("av-file-start-end-timecodes") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Do Clips Contain Sound Music:</td><td>").append(maps.get("do-clips-contain-sound-music") != null ? maps.get("do-clips-contain-sound-music") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Do Clips Contain Talent/Actors:</td><td>").append(maps.get("do-clips-contain-talent-actors") != null ? maps.get("do-clips-contain-talent-actors") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Description/Context of Usage:</td><td>").append(maps.get("description-context-of-usage") != null ? maps.get("description-context-of-usage") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Additional IPs:</td><td>").append(maps.get("additional-ips") != null ? maps.get("additional-ips") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Clearance Sought:</td><td>").append(maps.get("clearance-sought") != null ? maps.get("clearance-sought") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Name/Meeting Name/Date for Watermark:</td><td>").append(maps.get("name-meeting-name-date-for-watermark") != null ? maps.get("name-meeting-name-date-for-watermark") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Meeting Date:</td><td>").append(maps.get("meeting-date") != null ? maps.get("meeting-date") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Partner Name / Account Name:</td><td>").append(maps.get("partner-name-account-name") != null ? maps.get("partner-name-account-name") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Location or Platform:</td><td>").append(maps.get("location-or-platform") != null ? maps.get("location-or-platform") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Number of External Meeting Attendees:</td><td>").append(maps.get("number-external-meeting-attendees") != null ? maps.get("number-external-meeting-attendees") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Security:</td><td>").append(maps.get("security") != null ? maps.get("security") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Delivery Instructions and Additional Notes:</td><td>").append(maps.get("delivery-instructions-and-additional-notes") != null ? maps.get("delivery-instructions-and-additional-notes") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Reference File Names:</td><td>").append(maps.get("reference-file-names") != null ? maps.get("reference-file-names") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Action:</td><td>").append(maps.get("action") != null ? maps.get("action") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Episode Number:</td><td>").append(maps.get("episode-number") != null ? maps.get("episode-number") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Intended Use:</td><td>").append(maps.get("intended-use") != null ? maps.get("intended-use") : "").append("</td></tr>");
		htmlMsg.append("<tr><td>Asset Description:</td><td>").append(maps.get("asset-description") != null ? maps.get("asset-description") : "").append("</td></tr>");
		htmlMsg.append("</table>");

		htmlMsg.append("</body></html>");

		ByteArrayDataSource imageDS = null;
		if (flag) {
			imageDS = new ByteArrayDataSource(imageStream, "image/png");
		}

		HtmlEmail email = new HtmlEmail();
		email.setCharset(StandardCharsets.UTF_8.name());

		try {
			// add any environment admins
			email = CAFUtils.addAdminAddressesFromConfig(email, emailSettingsConfig, CAFConstants.USER_SITE_VALUE_CAF);

			email.setSubject("CAF Asset Request Confirmation");
			email.setMsg(htmlMsg.toString());
			if (flag == true) {
				email.attach(imageDS, "attachment", "attachment");
			}
			MessageGateway<Email> messageGateway;
			messageGateway = messageGatewayService.getGateway(Email.class);
			messageGateway.send(email);

			logger.info("email sent successfully");
		} catch (EmailException e) {
			logger.error("email sending error", e);
		}
	}
}
