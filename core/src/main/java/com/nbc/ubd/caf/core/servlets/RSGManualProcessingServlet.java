package com.nbc.ubd.caf.core.servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component(
        immediate = true,
        service = Servlet.class,
        property = {
                Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to kick off the RSG job process. Must be in the local administrators group.",
                "service.ranking=1001"
        }
)
@SlingServletResourceTypes(
        resourceTypes = "caf/components/services/rsg-manual-processing",
        methods = HttpConstants.METHOD_GET
)
public class RSGManualProcessingServlet extends SlingSafeMethodsServlet {

    private static final long serialVersionUID = 1L;

    @Reference
    private transient JobManager jobManager;

    private static final Logger logger = LoggerFactory.getLogger(RSGManualProcessingServlet.class);

    @Override
    protected void doGet(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        logger.debug("RSG job manually invoked");

        Map<String, Object> message = new ConcurrentHashMap<>();

        // Gather query parameters safely
        addIfNotEmpty(message, CAFConstants.QSTRING_CONTRACT_NUMBERS, request.getParameter(CAFConstants.QSTRING_CONTRACT_NUMBERS));
        addIfNotEmpty(message, CAFConstants.QSTRING_DO_JOBS, request.getParameter(CAFConstants.QSTRING_DO_JOBS));
        addIfNotEmpty(message, CAFConstants.QSTRING_RSG_DO_POSITIVE_JOB, request.getParameter(CAFConstants.QSTRING_RSG_DO_POSITIVE_JOB));
        addIfNotEmpty(message, CAFConstants.QSTRING_RSG_DO_NEGATIVE_JOB, request.getParameter(CAFConstants.QSTRING_RSG_DO_NEGATIVE_JOB));
        addIfNotEmpty(message, CAFConstants.QSTRING_RSG_DO_INACTIVATE_JOB, request.getParameter(CAFConstants.QSTRING_RSG_DO_INACTIVATE_JOB));
        addIfNotEmpty(message, CAFConstants.QSTRING_RSG_DO_COMPANY_CUG_ADDS, request.getParameter(CAFConstants.QSTRING_RSG_DO_COMPANY_CUG_ADDS));
        addIfNotEmpty(message, CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, request.getParameter(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS));

        // Submit the job
        jobManager.addJob(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC, message);

        // Build JSON response
        JsonObject jsonResponse = new JsonObject();
        jsonResponse.addProperty("status", "success");
        jsonResponse.addProperty("topic", CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC);

        // Convert parameters to JSON array
        JsonArray paramsArray = new JsonArray();
        message.forEach((key, value) -> {
            JsonObject param = new JsonObject();
            param.addProperty("key", key);
            param.addProperty("value", String.valueOf(value));
            paramsArray.add(param);
        });
        jsonResponse.add("parameters", paramsArray);

        logger.info("RSG orchestration job started successfully with {} parameters", message.size());
        response.getWriter().write(jsonResponse.toString());
    }

    /**
     * Utility method to add a parameter to the message map only if it's non-empty.
     */
    private void addIfNotEmpty(Map<String, Object> map, String key, String value) {
        if (StringUtils.isNotEmpty(value)) {
            map.put(key, value);
        }
    }
}
