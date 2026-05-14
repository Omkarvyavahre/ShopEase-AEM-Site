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

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingConstants;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to return the rsg ids applied throughout a parent node's folder tree.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/get-rsg-ids", methods = HttpConstants.METHOD_GET)
public class GetRSGIdsOnFolders extends SlingSafeMethodsServlet {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient CAFPermissionsService cafPermissionsService;

    private static final long serialVersionUID = 1L;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doGet(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        logger.trace("Inside doGet() of {}", this.getClass().toString());

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        String path = request.getParameter(SlingConstants.PROPERTY_PATH);

        JsonObject returnObject = new JsonObject();
        int returnStatus = SlingHttpServletResponse.SC_OK;

        if (!StringUtils.isEmpty(path)) {

            long startTime = System.currentTimeMillis();

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                path = URLDecoder.decode(path, StandardCharsets.UTF_8.name());

                Map<String, String[]> mapPaths = cafPermissionsService.getRsgIdsOnFolders(path, serviceResourceResolver);

                long runTime = System.currentTimeMillis() - startTime;

                JsonObject jObject = new Gson().toJsonTree(mapPaths).getAsJsonObject();

                returnObject.add("paths", jObject);

                returnObject.addProperty(CAFConstants.QUERY_EXECUTION_MS, runTime);

            } catch (RepositoryException e) {
                returnStatus = SlingHttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            }
        }

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setStatus(returnStatus);

        response.getWriter().write(returnObject.toString());

        logger.debug("End of doGet() {} servlet {}", this.getClass().toString(), returnObject);
    }
}
