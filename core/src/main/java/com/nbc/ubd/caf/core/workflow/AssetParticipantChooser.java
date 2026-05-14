package com.nbc.ubd.caf.core.workflow;


import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.ParticipantStepChooser;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.commons.Externalizer;
import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.nbc.ubd.caf.core.config.EmailSettingsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.mail.Email;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Component(service = ParticipantStepChooser.class, immediate = true, property = {"process.label=NBCU Workflow Participant Chooser"})
public class AssetParticipantChooser implements ParticipantStepChooser {

    @Reference
    private transient MessageGatewayService messageGatewayService;

    @Reference
    private transient Externalizer externalizer;

    @Reference
    private transient EmailSettingsConfig emailSettingsConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public String getParticipant(WorkItem workItem, WorkflowSession workflowSession, MetaDataMap args) throws WorkflowException {

        logger.info("Dynamic Participant Step Initiated");
        String participant = ""; // TODO wjb -- identify who to send this email to
        // mailService.formAuthors();
        logger.info("process args--------" + args.get("PROCESS_ARGS", "string").toString());
        Map<String, String> maps = new HashMap<String, String>();
        maps.put("rejectedby", args.get("PROCESS_ARGS", "string").toString());

        MetaDataMap map = workItem.getWorkflowData().getMetaDataMap();
        String site = map.get(CAFConstants.REG_INPUT_SITE, String.class);

        sendRejectedEmail(maps, site);

        return participant;

    }

    private void sendRejectedEmail(Map<String, String> map, String site) {

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

            String fromAddress = "";
            StringBuilder htmlMsg = new StringBuilder();

            if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)) {
                htmlMsg = CAFUtils.getEmailHeader();

                String rejectedBy = "";
                if (null != map.get("rejectedby")) {
                    rejectedBy = "<b>Rejected by :</b>" + map.get("rejectedby") + "<br/>";
                }

                htmlMsg.append(rejectedBy);
                htmlMsg.append("<b>Re-Submit Here:</b> " + externalizer.publishLink(serviceResourceResolver, "/") + "content/asset-share-commons/en/assetrequest.html");
            }

            else if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
                fromAddress = CAFConstants.FROM_ADDRESS_ULH;

                htmlMsg = CAFUtils.getEmailHeader_ULH();

                String rejectedBy = "";
                if (null != map.get("rejectedby")) {
                    rejectedBy = "<b>Rejected by :</b>" + map.get("rejectedby") + "<br/>";
                }

                htmlMsg.append(rejectedBy);
                htmlMsg.append("<b>Re-Submit Here:</b> " + externalizer.publishLink(serviceResourceResolver, "/") + "content/asset-share-commons/en/assetrequest.html");
            }

            HtmlEmail email = new HtmlEmail();
            email.setCharset(StandardCharsets.UTF_8.name());

            // add any environment admins
            email = CAFUtils.addAdminAddressesFromConfig(email, emailSettingsConfig, site);

            // TODO wjb -- determine who to send this email to
            //  email.addTo(strEmail);

            email.setSubject(site.toUpperCase() + " Account Registration Complete");
            email.setMsg(htmlMsg.toString());

            if (StringUtils.isNotEmpty(fromAddress)) {
                email.setFrom(fromAddress);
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