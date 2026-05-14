package com.nbc.ubd.caf.core.servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AuthorUserSyncServletConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.http.HttpStatus;
import org.apache.jackrabbit.oak.spi.security.user.UserConstants;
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

/**
 * Servlet that accepts user sync requests from publish
 */
@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to accept user sync requests from publish",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/author-user-sync", methods = HttpConstants.METHOD_POST)
public class AuthorUserSyncServlet extends SlingAllMethodsServlet {
    private static final long serialVersionUID = 1L;

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient JobManager jobManager;

    @Reference
    private transient AuthorUserSyncServletConfig authorUserSyncServletConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doPost(final SlingHttpServletRequest req,
                          final SlingHttpServletResponse resp) throws ServletException, IOException {

        logger.trace("in AuthorUserSyncServlet");

        resp.setContentType(CAFConstants.APPLICATION_JSON);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

        JsonObject returnObject = new JsonObject();

        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            returnObject.addProperty(CAFConstants.MSG, "{ \"error\": \"servlet can only be run on author\" }");
        } else {

            if (authorUserSyncServletConfig.isDisable_execution()) {
                returnObject.addProperty(CAFConstants.MSG, "{ \"msg\": \"servlet disabled in env var / config\" }");
            } else {

                Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
                JsonObject obj = reqInput.getLeft();
                if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
                    return;
                }

                JsonObject requestObj = new Gson().fromJson(obj, JsonObject.class);

                final String userNodePath = requestObj.get(CAFConstants.USER_NODE_PATH).getAsString();
                final String authorizableId = requestObj.get(UserConstants.REP_AUTHORIZABLE_ID).getAsString();

                logger.trace("user node path is {}", userNodePath);

                String exitMsg = "";
                if (StringUtils.isEmpty(userNodePath) || !userNodePath.startsWith(CAFConstants.HOME_USERS_PATH)) {
                    exitMsg = "proper user node path not provided";
                }

                if (StringUtils.isEmpty(authorizableId)) {
                    exitMsg = "no authorizableId provided";
                }

                if (!StringUtils.isEmpty(exitMsg)) {
                    returnObject.addProperty(CAFConstants.MSG, exitMsg);
                    resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
                }

                else {
                    // start job to update on author. Ordered job to prevent rapid write conflicts
                    Map<String, Object> message = new HashMap<>();
                    message.put(CAFConstants.USER_NODE_PATH, userNodePath);
                    message.put(CAFConstants.AUTHORIZABLE_ID, authorizableId);
                    message.put(CAFConstants.JOB_PROPERTY_REQUEST_OBJECT, new Gson().toJson(requestObj));
                    jobManager.addJob(CAFConstants.TOPIC_USER_SYNC_UPDATE_AUTHOR, message);
                }
            }
        }

        // return
        resp.getWriter().write(returnObject.toString());

        logger.trace("End of doPost() {}", this.getClass());
    }
}
