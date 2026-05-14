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

import com.adobe.granite.asset.api.Asset;
import com.adobe.granite.asset.api.AssetManager;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.ReplicationStatus;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Used to remove assets from author. Must be in the local administrators group.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/delete-asset", methods = HttpConstants.METHOD_GET)
public class DeleteAssetServlet extends SlingSafeMethodsServlet {

    @Reference
    private transient Replicator replicator;

    @Reference
    private transient RunModesConfig runModesConfig;

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        int returnStatus = 200;
        String returnMessage = "";
        boolean deactivated = false;
        boolean deleted = false;

        String nodePath = "";

        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            returnStatus = 500;
            returnMessage = "servlet can only be run on author";
        } else {
            nodePath = request.getParameter("path");

            if (null == nodePath || nodePath.trim().length() == 0) {
                nodePath = "";
                returnStatus = 500;
                returnMessage = "path not provided";
            } else {

                nodePath = nodePath.trim();

                if (!nodePath.startsWith("/content/dam/")) {
                    returnStatus = 500;
                    returnMessage = "path not in /content/dam/";
                } else {
                    ResourceResolver resourceResolver = request.getResourceResolver();
                    final AssetManager assetManager = resourceResolver.adaptTo(AssetManager.class);

                    Asset asset = assetManager.getAsset(nodePath);

                    if (null == asset) {
                        returnStatus = 404;
                        returnMessage = "path not found in repository";
                    } else {
                        ReplicationStatus status = asset.adaptTo(ReplicationStatus.class);

                        boolean proceed = true;

                        if (status.isActivated()) {
                            // deactivate
                            Session session = resourceResolver.adaptTo(Session.class);
                            try {
                                replicator.replicate(session, ReplicationActionType.DEACTIVATE, nodePath);
                                deactivated = true;
                            } catch (ReplicationException e) {
                                returnStatus = 500;
                                returnMessage = "Could not deactivate, halting. Error message: " + e.getMessage();

                                proceed = false;
                            }
                        }

                        if (proceed) {
                            Node assetNode = asset.adaptTo(Node.class);
                            try {
                                assetNode.remove();
                                Session session = assetNode.getSession();
                                session.refresh(true);
                                session.save();
                                returnMessage = "deleted successfully";
                            } catch (RepositoryException e) {
                                returnStatus = 500;
                                returnMessage = "Error message: " + e.getMessage();
                            }
                        }
                    }
                }
            }
        }

        response.getWriter().write("{ \"status\": " + returnStatus + ", \"path\": \"" + nodePath + "\", \"deactivated\": " + deactivated + ", \"deleted\": " + deleted + ", \"message\": \"" + returnMessage + "\" }");
    }
}
