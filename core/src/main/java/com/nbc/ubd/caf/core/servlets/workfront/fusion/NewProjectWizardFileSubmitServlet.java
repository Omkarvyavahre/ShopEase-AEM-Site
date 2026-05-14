package com.nbc.ubd.caf.core.servlets.workfront.fusion;

import com.day.cq.dam.api.Asset;
import com.day.cq.dam.api.AssetManager;
import org.apache.commons.io.FilenameUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.Session;
import javax.servlet.Servlet;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

@Component(
        immediate = true,
        service = Servlet.class,
        property = {
                Constants.SERVICE_DESCRIPTION + "=CAF servlet to store wizard file uploads as dam:Assets in dated + unique subfolders",
                "service.ranking=1001"
        }
)
@SlingServletResourceTypes(
        resourceTypes = "caf/components/services/workfront/fusion/new-project-wizard-file-submit",
        methods = HttpConstants.METHOD_POST
)
public class NewProjectWizardFileSubmitServlet extends SlingAllMethodsServlet {

    private static final Logger logger = LoggerFactory.getLogger(NewProjectWizardFileSubmitServlet.class);
    private static final String BASE_PATH = "/content/dam/caf/workfront/new-projects-wizard/uploads";

    @Override
    protected void doPost(SlingHttpServletRequest req, SlingHttpServletResponse resp) {
        Session session = null;

        try {
            String aem_id = req.getParameter("aem_id");
            String fileName = req.getRequestParameter("file").getFileName();
            String mimeType = req.getRequestParameter("file").getContentType();
            InputStream fileStream = req.getRequestParameter("file").getInputStream();

            // Folder names
            String year = new SimpleDateFormat("yyyy").format(new Date());
            String month = new SimpleDateFormat("MM").format(new Date());
            String day = new SimpleDateFormat("dd").format(new Date());
            String todayFolder = String.format("%s/%s/%s/%s", BASE_PATH, year, month, day);
            String submissionUploadsFolder = String.format("%s/%s", todayFolder, aem_id);

            session = req.getResourceResolver().adaptTo(Session.class);
            AssetManager assetManager = req.getResourceResolver().adaptTo(AssetManager.class);

            if (assetManager == null) {
                logger.error("AssetManager is null. Ensure this servlet runs under /content/dam path.");
                resp.setStatus(500);
                return;
            }

            // Ensure folder path exists
            assert session != null;
            Node submissionNode = ensureFolder(session, submissionUploadsFolder);

            // Full asset path
            String safeFileName = FilenameUtils.getName(fileName);
            String assetPath = submissionNode.getPath() + "/" + safeFileName;

            // Create dam:Asset
            Asset asset = assetManager.createAsset(
                    assetPath,
                    fileStream,
                    mimeType,
                    true
            );

            // Set metadata
            Node assetNode = session.getNode(assetPath);
            if (assetNode.hasNode("jcr:content/metadata")) {
                Node metadata = assetNode.getNode("jcr:content/metadata");
                metadata.setProperty("dc:format", mimeType);
                metadata.setProperty("dc:title", safeFileName);
                metadata.setProperty("jcr:lastModified", Calendar.getInstance());
                session.save();
            }

            String mappedUrl = req.getResourceResolver().map(req, asset.getPath());
            logger.debug("Uploaded file saved as DAM Asset: {}", asset.getPath());

            resp.setStatus(200);
            resp.setContentType("application/json");
            resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
            resp.getWriter().write("{\"url\": \"" + mappedUrl + "\"}");

        } catch (Exception e) {
            logger.error("Upload failed", e);
            if (session != null && session.isLive()) {
                try { session.refresh(false); } catch (Exception ignored) {}
            }
            resp.setStatus(500);
        }
    }

    /**
     * Ensures a folder path exists in the JCR under /content/dam.
     * Creates intermediate folders if missing.
     */
    private Node ensureFolder(Session session, String path) throws Exception {
        String[] parts = path.split("/");
        StringBuilder currentPath = new StringBuilder();
        Node currentNode = session.getRootNode();

        for (String part : parts) {
            if (part.isEmpty()) continue;
            currentPath.append("/").append(part);

            if (!session.nodeExists(currentPath.toString())) {
                // Use sling:Folder for intermediate DAM folders
                currentNode = currentNode.addNode(part, "sling:Folder");
                session.save();
            } else {
                currentNode = session.getNode(currentPath.toString());
            }
        }

        return currentNode;
    }
}
