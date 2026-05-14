package com.nbc.ubd.caf.core.servlets;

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
import java.util.HashMap;
import java.util.Map;

@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to update fonts upload status, from Azure.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/update-fonts-upload-status", methods = HttpConstants.METHOD_POST)
public class UpdateFontsUploadStatusServlet extends SlingAllMethodsServlet {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    private static final long serialVersionUID = 1L;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doPost(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        logger.trace("Inside doPost() of {}", this.getClass().toString());

        response.setContentType(CAFConstants.APPLICATION_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        JsonObject returnObject = new JsonObject();
        int returnStatus = SlingHttpServletResponse.SC_OK;

        if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(request, response);
            JsonObject obj = reqInput.getLeft();
            if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
                returnStatus = SlingHttpServletResponse.SC_BAD_REQUEST;
                returnObject.addProperty("status", SlingHttpServletResponse.SC_BAD_REQUEST);
            }

            String updateType = obj.get("UpdateType").getAsString();
            String assetPath = obj.get("AssetPath").getAsString();

            if (StringUtils.isEmpty(updateType) || StringUtils.isEmpty(assetPath)) {
                returnObject.addProperty("status", "error: updateType or assetPath is empty");
                returnStatus = SlingHttpServletResponse.SC_BAD_REQUEST;
            } else {
                Map<String, Object> message = new HashMap<>();
                message.put(CAFConstants.NODE_PATH, assetPath);
                message.put(CAFConstants.UPDATE_TYPE, updateType);

                jobManager.addJob(CAFConstants.TOPIC_AZURE_UPDATE_FONTS_UPLOAD_STATUS, message);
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
