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

import com.day.cq.commons.Externalizer;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AuthorConnectionConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.CAFEventAuditingService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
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

import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to create audit entries.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/add-audit-entry", methods = HttpConstants.METHOD_POST)
public class AddAuditEntryServlet extends SlingAllMethodsServlet {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient AuthorConnectionConfig authorConnectionConfig;

    @Reference
    private transient Externalizer externalizer;

    private static final long serialVersionUID = 1L;

    @Reference
    private transient CAFEventAuditingService auditingService;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doPost(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        logger.trace("Inside doPost() of {}", this.getClass().toString());

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        String aemUserId = request.getParameter(CAFConstants.QSTRING_AEM_USER_ID);
        String aemAssetPath = request.getParameter(CAFConstants.QSTRING_ASSET_PATH);
        String eventName = request.getParameter(CAFConstants.EVENT);

        JsonObject returnObject = new JsonObject();
        int returnStatus = SlingHttpServletResponse.SC_INTERNAL_SERVER_ERROR;

        if (StringUtils.isEmpty(aemUserId)) {
            aemUserId = request.getResourceResolver().getUserID();
        }

        if (!StringUtils.isEmpty(aemUserId) && !StringUtils.isEmpty(aemAssetPath) && !StringUtils.isEmpty(eventName)) {

            boolean success = false;

            if (runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {
                try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
                    CAFUtils.addAuditEntriesFromPublishToAuthorForDownload(aemUserId, new String[]{aemAssetPath}, eventName, authorConnectionConfig.getAuthor_servlet_u(), authorConnectionConfig.getAuthor_servlet_p(), externalizer, serviceResourceResolver);
                    returnStatus = SlingHttpServletResponse.SC_OK;
                }
            }
            else {

                if (eventName.equalsIgnoreCase(CAFConstants.ASSET_DOWNLOADED)) {
                    success = auditingService.addDownloadEntry(aemUserId, aemAssetPath);
                } else if (eventName.equalsIgnoreCase(CAFConstants.CAF_TERMS_ACCEPTED)) {
                    success = auditingService.addCAFTermsAgreementEntry(aemUserId, aemAssetPath);
                }

                if (success) {
                    returnStatus = SlingHttpServletResponse.SC_OK;
                } else {
                    returnObject.addProperty(CAFConstants.STATUS, "invalid input");
                }
            }
        }

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setStatus(returnStatus);

        logger.debug("In finally block of doPost()");
        response.getWriter().write(returnObject.toString());

        logger.trace("End of doPost() {} servlet {}", this.getClass(), returnObject);

    }
}
