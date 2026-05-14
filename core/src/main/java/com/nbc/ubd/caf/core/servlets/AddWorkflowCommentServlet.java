package com.nbc.ubd.caf.core.servlets;

import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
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
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/**
 * Servlet that adds provided workflow comment to the provided workflow instance's
 * comments history.
 */
@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet for adding a comment to a workflow item",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/add-workflow-comment", methods = HttpConstants.METHOD_POST)
public class AddWorkflowCommentServlet extends SlingAllMethodsServlet {

    private static final long serialVersionUID = 1L;

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doPost(final SlingHttpServletRequest req,
                          final SlingHttpServletResponse response) throws ServletException, IOException {

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        String returnMessage = "{ }";

        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            returnMessage = "{ \"error\": \"servlet can only be run on author\" }";
        }

        final String path = req.getParameter("path");
        final String comments = req.getParameter("comments");
        final String username = (String) req.getAttribute("org.osgi.service.http.authentication.remote.user");

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

            final Session session = serviceResourceResolver.adaptTo(Session.class);

            String lastHistoryNodeName = "";
            Resource resource = serviceResourceResolver.getResource(path + "/history");
            Iterator<Resource> children = resource.listChildren();
            while (children.hasNext()) {
                Resource child = children.next();
                lastHistoryNodeName = child.getPath();
            }

            // set username
            Node historyNode = session.getNode(lastHistoryNodeName);
            historyNode.setProperty("user", username);

            // set comment
            Node historyMetadataNode = session.getNode(lastHistoryNodeName + "/workItem/metaData");
            historyMetadataNode.setProperty("comment", comments);

            session.refresh(true);
            session.save();

        } catch (RepositoryException e) {
            logger.error("error in servlet", e);
        }

        /*
        //session = resourceResolver.adaptTo(Session.class);

        final WorkflowSession wfSession = resourceResolver.adaptTo(WorkflowSession.class);

        Resource resource = resourceResolver.getResource(path + "/workItems");
        Iterator<Resource> children = resource.listChildren();
        String wfItemNodeName = "";

        while (children.hasNext()) {
            Resource child = children.next();
            wfItemNodeName = child.getPath();
        }

        WorkItem workItem = null;
        try {
            workItem = wfSession.getWorkItem(wfItemNodeName);
        } catch (WorkflowException e) {
            e.printStackTrace();
        }

        workItem.getWorkflowData().getMetaDataMap().put("comment", comments + "-1");
        workItem.getMetaDataMap().put("comment", comments + "-2");
        workItem.getWorkflowData().getMetaDataMap().put("comment", comments + "-3");


        wfSession.updateWorkflowData(workItem.getWorkflow(), workItem.getWorkflowData());
*/
        response.getWriter().write(returnMessage);
    }
}
