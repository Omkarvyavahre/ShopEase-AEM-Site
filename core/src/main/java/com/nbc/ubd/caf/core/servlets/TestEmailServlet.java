/*
 *  Copyright 2015 Adobe Systems Incorporated
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package com.nbc.ubd.caf.core.servlets;

import com.day.cq.mailer.MessageGateway;
import com.day.cq.mailer.MessageGatewayService;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.mail.Email;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Servlet that writes some sample content into the response. It is mounted for
 * all resources of a specific Sling resource type. The
 * {@link SlingSafeMethodsServlet} shall be used for HTTP methods that are
 * idempotent. For write operations use the {@link SlingAllMethodsServlet}.
 */
@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to test email sending. Must be in the local administrators group.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/test-email", methods = HttpConstants.METHOD_GET)
public class TestEmailServlet extends SlingSafeMethodsServlet {

    @Reference
    private transient JobManager jobManager;

    private static final long serialVersionUID = 1L;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient MessageGatewayService messageGatewayService;

    @Override
    protected void doGet(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        Map<String, Object> message = new HashMap<>();

        jobManager.addJob(CAFConstants.TOPIC_MANUAL_GROUPS_EXPIRATION, message);

        response.setContentType("text/plain");

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

            //emailPasswordToNewUser(request.getParameter("email"), request.getParameter("firstname"), "", "CAF/ULH", serviceResourceResolver);

        }
    }

    private void emailPasswordToNewUser(String strEmail, String firstname, String p, String site, ResourceResolver resourceResolver) {

        logger.debug("-----Email Service Initiated------");

        StringBuilder htmlMsg = CAFUtils.getEmailHeader();

        // opening text
        htmlMsg.append("<div class=\"text\">Hello ").append(firstname).append(", your Creative Asset Factory account is ready. Your username is ");
        htmlMsg.append(strEmail);
        htmlMsg.append(". To establish your password, click the link below, enter your email address, click Continue, and then click \"Forgot your password?\" ");
        htmlMsg.append("to complete the password reset process. <br />&nbsp;<br /><a href=\"");
        htmlMsg.append("https://creativeassets.nbcuni.com/").append("conf/caf/services/redirect-oauth");
        htmlMsg.append("\">Click here</a> to log into CAF.");
        htmlMsg.append("</div>");

        htmlMsg.append("</body></html>");

        try {
            HtmlEmail email = new HtmlEmail();
            email.setCharset(StandardCharsets.UTF_8.name());

            // add any environment admins
            email.addTo(strEmail);

            email.setSubject(site.toUpperCase() + " Account Registration Complete");
            email.setMsg(htmlMsg.toString());

            MessageGateway<Email> messageGateway;
            messageGateway = messageGatewayService.getGateway(Email.class);
            messageGateway.send(email);

            logger.debug("email sent successfully to new user");
        } catch (EmailException e) {
            logger.error("email sending error", e);
        }
    }
}
