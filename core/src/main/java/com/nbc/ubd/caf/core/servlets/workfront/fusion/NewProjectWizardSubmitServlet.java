package com.nbc.ubd.caf.core.servlets.workfront.fusion;

import com.day.cq.commons.Externalizer;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.WorkfrontFusionConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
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

@Component(
        immediate = true,
        service = Servlet.class,
        property = {
                Constants.SERVICE_DESCRIPTION + "=CAF servlet to submit new project wizard as JSON to Workfront Fusion (with file URLs)",
                "service.ranking=1001"
        }
)
@SlingServletResourceTypes(
        resourceTypes = "caf/components/services/workfront/fusion/new-project-wizard-submit",
        methods = HttpConstants.METHOD_POST
)
public class NewProjectWizardSubmitServlet extends SlingAllMethodsServlet {

    private static final long serialVersionUID = 1L;
    private static final Logger logger = LoggerFactory.getLogger(NewProjectWizardSubmitServlet.class);

    @Reference
    private transient WorkfrontFusionConfig workfrontFusionConfig;

    @Reference
    private transient Externalizer externalizer;

    @Override
    protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
            throws ServletException, IOException {

        logger.trace("Inside doPost() of {}", this.getClass());

        resp.setContentType(CAFConstants.APPLICATION_JSON);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

        JsonObject returnObject = new JsonObject();
        int returnStatus = SlingHttpServletResponse.SC_OK;

        // === Parse JSON body ===
        Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
        JsonObject obj = reqInput.getLeft();
        if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
            logger.warn("Bad request: invalid or missing JSON body");
            return;
        }

        JsonObject jsonObject = new Gson().fromJson(obj, JsonObject.class);
        logger.debug("Parsed JSON input: {}", jsonObject);

        // === Convert uploaded file paths to absolute author URLs ===
        if (jsonObject.has("uploaded_files")) {
            try {
                JsonArray updatedFiles = new JsonArray();
                JsonArray files = jsonObject.getAsJsonArray("uploaded_files");

                String authorBaseUrl = externalizer.authorLink(req.getResourceResolver(), "/");
                if (authorBaseUrl.endsWith("/")) {
                    authorBaseUrl = authorBaseUrl.substring(0, authorBaseUrl.length() - 1);
                }

                for (JsonElement element : files) {
                    String path = element.getAsString();
                    // Ensure leading slash
                    if (!path.startsWith("/")) path = "/" + path;

                    String absoluteUrl = authorBaseUrl + path;
                    updatedFiles.add(absoluteUrl);
                    logger.debug("Converted file path to absolute URL: {}", absoluteUrl);
                }

                jsonObject.add("uploaded_files", updatedFiles);
            } catch (Exception e) {
                logger.error("Error converting uploaded file paths to absolute author URLs", e);
            }
        }

        // === Prepare Fusion request ===
        RequestConfig requestConfig = RequestConfig.custom()
                .setRedirectsEnabled(false)
                .build();

        try (CloseableHttpClient client = HttpClients.custom().disableAutomaticRetries().build()) {

            String fusionUrl = workfrontFusionConfig.getNew_project_form_submissions_url();
            HttpPost post = new HttpPost(fusionUrl);
            post.setConfig(requestConfig);
            post.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);

            // === Forward JSON payload to Fusion ===
            String jsonString = new Gson().toJson(jsonObject);
            logger.debug("Sending JSON payload to Fusion: {}", jsonString);

            StringEntity entity = new StringEntity(jsonString, ContentType.APPLICATION_JSON);
            post.setEntity(entity);

            try (CloseableHttpResponse fusionResp = client.execute(post)) {
                returnStatus = fusionResp.getStatusLine().getStatusCode();
                logger.debug("Fusion response status: {}", returnStatus);
            }

        } catch (Exception e) {
            logger.error("Error submitting JSON form to Fusion", e);
            returnStatus = SlingHttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        }

        // === Build and return response ===
        resp.setStatus(returnStatus);
        returnObject.addProperty("success", returnStatus == SlingHttpServletResponse.SC_OK);
        resp.getWriter().write(returnObject.toString());

        logger.trace("End of doPost() for {} with response: {}", this.getClass(), returnObject);
    }
}
