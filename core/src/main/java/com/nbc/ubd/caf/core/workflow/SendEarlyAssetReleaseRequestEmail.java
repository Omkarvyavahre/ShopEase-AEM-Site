package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.config.EmailSettingsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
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

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Send Early Asset Release Request Email" })
public class SendEarlyAssetReleaseRequestEmail implements WorkflowProcess {

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	private transient EmailSettingsConfig emailSettingsConfig;

	static boolean flag;

	static Resource res;


	@Override
	public void execute(WorkItem item, WorkflowSession wfsession, MetaDataMap args) throws WorkflowException {
		logger.info("-------Early Asset Release Request Form-------");
		String paylod[] = item.getWorkflowData().getPayload().toString().split("/");
		String assetRequestFolder = paylod[paylod.length - 2];
		String assetRequestNumber = paylod[paylod.length - 1];
		String pageName = paylod[paylod.length - 3];

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

			InputStream imageStream = null;

			res = serviceResourceResolver.getResource("/content/usergenerated/asset-share-commons/en/" + pageName
					+ "/" + assetRequestFolder + "/" + assetRequestNumber);
			ValueMap property = res.adaptTo(ValueMap.class);
			flag = false;
			logger.info("flag---" + flag);
			if (res.hasChildren()) {
				flag = true;
				Iterator<Resource> ite = res.getChildren().iterator();
				while (ite.hasNext()) {
					Node node = ite.next().adaptTo(Node.class);
					Node node1 = node.getNode(JcrConstants.JCR_CONTENT);
					Binary imageBinary = node1.getProperty(JcrConstants.JCR_DATA).getBinary();
					imageStream = imageBinary.getStream();

				}
			}
			Map<String, String> maps = new HashMap<String, String>();
			maps.put("summary", property.get("summary", String.class));
			maps.put("requestersfullname", property.get("requestersfullname", String.class));
			maps.put("requestersemailaddress", property.get("requestersemailaddress", String.class));
			maps.put("requestersregionalteam", property.get("requestersregionalteam", String.class));
			maps.put("VP", property.get("selectyourVP", String.class));
			maps.put("licenseecategory", property.get("licenseecategory", String.class));
			maps.put("existinguniversallicensee", property.get("existinguniversallicensee", String.class));
			maps.put("creditreviewer", property.get("creditreviewer", String.class));
			maps.put("executedNDAlast20mos", property.get("executedNDAlast20mos", String.class));
			maps.put("creativecontactsfullnames", property.get("creativecontactsfullnames", String.class));
			maps.put("creativecontactsemailaddress", property.get("creativecontactsemailaddress", String.class));
			maps.put("whyneedearlyaccess", property.get("whyneedearlyaccess", String.class));
			maps.put("licenseewithmaterials", property.get("licenseewithmaterials", String.class));
			maps.put("licenseedistributeasset", property.get("licenseedistributeasset", String.class));
			maps.put("requestedRSG", property.get("requestedRSG", String.class));
			maps.put("accountsreceivablebalance", property.get("accountsreceivablebalance", String.class));
			maps.put("accountsrecbalance", property.get("accountsrecbalance", String.class));
			maps.put("mg", property.get("mg", String.class));
			maps.put("dealmakersfinancialreview", property.get("dealmakersfinancialreview", String.class));
			maps.put("propertiesrequested", property.get("propertiesrequested", String.class));
			maps.put("additionalinfo", property.get("additionalinfo", String.class));
			maps.put("verifiedcollectionrisk", property.get("verifiedcollectionrisk", String.class));

			sendEmail(maps, imageStream);
		} catch (RepositoryException e) {
			//	throw new RuntimeException(e);
			logger.error(" Error occurred in execute() {}", ExceptionUtils.getStackTrace(e));
		}
	}

	private void sendEmail(Map<String, String> maps,
								  InputStream imageStream) {

		try {
			logger.info("-----Email Service Initiated------");

			StringBuilder htmlMsg = CAFUtils.getEmailHeader();

			// opening text
			htmlMsg.append("<div class=\"text\">Your early asset release request has been submitted. The information below has been received and is under review.</div>");

			htmlMsg.append("<table>");
			htmlMsg.append("<tr><th>Field:</th><th>Value:</th></tr>");
			htmlMsg.append("<tr><td><b>Summary:</b></td><td>").append(maps.get("summary") != null ? maps.get("summary") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Requester’s Full Name :</b></td><td>").append(maps.get("requestersfullname") != null ? maps.get("requestersfullname") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Requester’s Email Address :</b></td><td>").append(maps.get("requestersemailaddress") != null ? maps.get("requestersemailaddress") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Requester’s Regional Team :</b></td><td>").append(maps.get("requestersregionalteam") != null ? maps.get("requestersregionalteam") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Licensee Category :</b></td><td>").append(maps.get("licenseecategory") != null ? maps.get("licenseecategory") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Select Your VP :</b></td><td>").append(maps.get("selectyourVP") != null ? maps.get("selectyourVP") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Is this an existing Universal Licensee :</b></td><td>").append(maps.get("existinguniversallicensee") != null ? maps.get("existinguniversallicensee") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Select Credit Reviewer :</b></td><td>").append(maps.get("creditreviewer") != null ? maps.get("creditreviewer") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Is a fully executed NDA from the last 20 mos. On file? :</b></td><td>").append(maps.get("executedNDAlast20mos") != null ? maps.get("executedNDAlast20mos") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Licensee Creative Contacts – Full Names (2 max) :</b></td><td>").append(maps.get("creativecontactsfullnames") != null ? maps.get("creativecontactsfullnames") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Licensee Creative Contacts – Email Address (2 max) :</b></td><td>").append(maps.get("creativecontactsemailaddress") != null ? maps.get("creativecontactsemailaddress") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Why does this licensee urgently need early access? (text) :</b></td><td>").append(maps.get("whyneedearlyaccess") != null ? maps.get("whyneedearlyaccess") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>What will the licensee do with the materials? (text) :</b></td><td>").append(maps.get("licenseewithmaterials") != null ? maps.get("licenseewithmaterials") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Will the licensee distribute asset to others?  :</b></td><td>").append(maps.get("licenseedistributeasset") != null ? maps.get("licenseedistributeasset") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Has a deal for this request been entered in RSG :</b></td><td>").append(maps.get("requestedRSG") != null ? maps.get("requestedRSG") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Is this licensees’ 90+ day Accounts Receivable balance the lesser of 50% of the MG or 100k? :</b></td><td>").append(maps.get("accountsreceivablebalance") != null ? maps.get("accountsreceivablebalance") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b><b>90+ Day Accounts Receivable Balance :</b></td><td>").append(maps.get("accountsrecbalance") != null ? maps.get("accountsrecbalance") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>MG :</b></td><td>").append(maps.get("mg") != null ? maps.get("mg") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Dealmaker’s Financial Review Notes :</b></td><td>").append(maps.get("dealmakersfinancialreview") != null ? maps.get("dealmakersfinancialreview") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Properties Requested :</b></td><td>").append(maps.get("propertiesrequested") != null ? maps.get("propertiesrequested") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>Additional Notes / Information :</b></td><td>").append(maps.get("additionalinfo") != null ? maps.get("additionalinfo") : "").append("</td></tr>");
			htmlMsg.append("<tr><td><b>I attest that I have verified the collection risk of this contract :</b></td><td>").append(maps.get("verifiedcollectionrisk") != null ? maps.get("verifiedcollectionrisk") : "").append("</td></tr>");
			htmlMsg.append("</table>");

			htmlMsg.append("</body></html>");

			HtmlEmail email = new HtmlEmail();
			email.setCharset(StandardCharsets.UTF_8.name());

			if (flag) {
				email.attach(new ByteArrayDataSource(imageStream, "image/png"), "attachment.png", StringUtils.EMPTY);
			}
			email.addTo(maps.get("VP"));

			// add any environment admins
			email = CAFUtils.addAdminAddressesFromConfig(email, emailSettingsConfig, CAFConstants.USER_SITE_VALUE_CAF);

			email.send();

		} catch (EmailException | IOException e) {
			logger.error(" Error occurred in sendEmail {}", ExceptionUtils.getStackTrace(e));
		}
	}
}
