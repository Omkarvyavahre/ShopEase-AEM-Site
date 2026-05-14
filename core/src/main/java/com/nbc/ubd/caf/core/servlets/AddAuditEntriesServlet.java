package com.nbc.ubd.caf.core.servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to create multiple audit entries from one request.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/add-audit-entries", methods = HttpConstants.METHOD_POST)
public class AddAuditEntriesServlet extends SlingAllMethodsServlet {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    private static final long serialVersionUID = 1L;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doPost(final SlingHttpServletRequest req,
                          final SlingHttpServletResponse resp) throws ServletException, IOException {

        logger.trace("Inside doPost() of {}", this.getClass());

        resp.setContentType(CAFConstants.APPLICATION_JSON);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

        Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
        JsonObject obj = reqInput.getLeft();
        if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
            return;
        }

        // Extract fields
        String userId = obj.has(CAFConstants.USER_ID) ? obj.get(CAFConstants.USER_ID).getAsString() : null;
        String eventName = obj.has(CAFConstants.EVENT) ? obj.get(CAFConstants.EVENT).getAsString() : null;

        List<String> assetPaths = new ArrayList<>();
        if (obj.has(CAFConstants.MULTI_ASSET_PATHS) && obj.get(CAFConstants.MULTI_ASSET_PATHS).isJsonArray()) {
            JsonArray array = obj.get(CAFConstants.MULTI_ASSET_PATHS).getAsJsonArray();
            // Pre-size the list to avoid resizing overhead
            assetPaths = new ArrayList<>(array.size());
            for (int i = 0; i < array.size(); i++) {
                assetPaths.add(array.get(i).getAsString());
            }
        }

        JsonObject returnObject = new JsonObject();

        if (StringUtils.isEmpty(userId)) {
            userId = req.getResourceResolver().getUserID();
        }

        if (StringUtils.isNotEmpty(userId) && StringUtils.isNotEmpty(eventName) && !assetPaths.isEmpty()) {

            if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

                // Process the asset paths in batches of 10
                final int batchSize = 10;
                for (int i = 0; i < assetPaths.size(); i += batchSize) {
                    // Create a sub-list representing one batch.
                    List<String> batch = assetPaths.subList(i, Math.min(i + batchSize, assetPaths.size()));

                    // Create the message for this batch.
                    Map<String, Object> message = new HashMap<>();
                    message.put(CAFConstants.MULTI_ASSET_PATHS, batch.toArray(new String[0]));
                    message.put(CAFConstants.USER_ID, userId);
                    message.put(CAFConstants.EVENT, eventName);

                    // Add a job for this batch.
                    jobManager.addJob(CAFConstants.TOPIC_ADD_AUDIT_ENTRIES, message);
                }
            }
        }

        resp.setStatus(SlingHttpServletResponse.SC_OK);
        returnObject.addProperty("success", true);
        resp.getWriter().write(returnObject.toString());

        logger.trace("End of doPost() {} servlet {}", this.getClass(), returnObject);
    }
}
