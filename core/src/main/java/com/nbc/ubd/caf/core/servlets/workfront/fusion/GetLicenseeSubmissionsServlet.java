package com.nbc.ubd.caf.core.servlets.workfront.fusion;

import com.google.gson.*;
import com.nbc.ubd.caf.core.config.WorkfrontFusionConfig;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Component(
        immediate = true,
        service = Servlet.class,
        property = {
                Constants.SERVICE_DESCRIPTION + "=CAF servlet to get submissions from Workfront made by the Licensee (with AEM enrichment)",
                "service.ranking=1001"
        }
)
@SlingServletResourceTypes(
        resourceTypes = "caf/components/services/workfront/get-licensee-submissions",
        methods = HttpConstants.METHOD_GET
)
public class GetLicenseeSubmissionsServlet extends SlingAllMethodsServlet {

    @Reference
    private transient WorkfrontFusionConfig workfrontFusionConfig;

    private static final Logger LOG = LoggerFactory.getLogger(GetLicenseeSubmissionsServlet.class);
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    @Override
    protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) throws IOException {
        response.setContentType("application/json");

        try (CloseableHttpClient client = HttpClients.createDefault()) {

            String userEmail = CAFUtils.UserAndGroupUtils.ResolveUserEmail(request);
            if (userEmail == null || userEmail.isEmpty()) {
                response.setStatus(400);
                response.getWriter().write("{\"error\":\"User email not found in profile.\"}");
                return;
            }

            String queryUrl = String.format(
                    workfrontFusionConfig.getLicensee_submissions_url(),
                    URLEncoder.encode(userEmail, StandardCharsets.UTF_8)
            );

            HttpGet httpGet = new HttpGet(queryUrl);
            httpGet.setHeader("apiKey", workfrontFusionConfig.getWorkfront_api_key());
            httpGet.setHeader("Accept", "application/json");

            RequestConfig config = RequestConfig.custom()
                    .setConnectTimeout(5000)
                    .setConnectionRequestTimeout(5000)
                    .setSocketTimeout(10000)
                    .build();
            httpGet.setConfig(config);

            HttpResponse wfResponse = client.execute(httpGet);
            int statusCode = wfResponse.getStatusLine().getStatusCode();

            if (statusCode != 200) {
                LOG.error("Workfront API call failed with HTTP {}", statusCode);
                response.setStatus(statusCode);
                response.getWriter().write("{\"error\":\"Workfront API error " + statusCode + "\"}");
                EntityUtils.consumeQuietly(wfResponse.getEntity());
                return;
            }

            HttpEntity entity = wfResponse.getEntity();
            String jsonResponse = entity != null ? IOUtils.toString(entity.getContent(), StandardCharsets.UTF_8) : "{}";
            EntityUtils.consumeQuietly(entity);

            // Parse and enrich the JSON
            JsonObject enrichedJson = enrichWorkfrontResponse(
                    JsonParser.parseString(jsonResponse).getAsJsonObject(),
                    request.getResourceResolver()
            );

            response.getWriter().write(gson.toJson(enrichedJson));

        } catch (Exception e) {
            LOG.error("Error fetching submissions from Workfront", e);
            response.setStatus(500);
            response.getWriter().write("{\"error\":\"Internal server error while fetching submissions.\"}");
        }
    }

    /**
     * Enriches Workfront response JSON with friendly names for product types and properties.
     */
    private JsonObject enrichWorkfrontResponse(JsonObject wfJson, ResourceResolver resolver) {
        Map<String, String> cache = new HashMap<>();

        if (wfJson.has("data") && wfJson.get("data").isJsonArray()) {
            JsonArray projects = wfJson.getAsJsonArray("data");

            for (JsonElement elem : projects) {
                if (!elem.isJsonObject()) continue;
                JsonObject project = elem.getAsJsonObject();

                if (!project.has("parameterValues")) continue;
                JsonObject pv = project.getAsJsonObject("parameterValues");

                // Product Type
                if (pv.has("DE:product_type")) {
                    String id = pv.get("DE:product_type").getAsString();
                    String label = resolveDisplayName(resolver, "/content/caf-data/rsg/categories/" + id.substring(0, 2) + "/" + id, cache);
                    if (StringUtils.isNotBlank(label)) {
                        pv.addProperty("DE:product_type_label", label);
                    }
                }

                // Property
                if (pv.has("DE:property")) {
                    String id = pv.get("DE:property").getAsString();
                    String label = resolveDisplayName(resolver, "/content/caf-data/rsg/properties/" + id.substring(0, 2) + "/" + id, cache);
                    if (StringUtils.isNotBlank(label)) {
                        pv.addProperty("DE:property_label", label);
                    }
                }
            }
        }

        return wfJson;
    }

    /**
     * Resolves a display name from AEM local data (category or property), with caching.
     */
    private String resolveDisplayName(ResourceResolver resolver, String path, Map<String, String> cache) {
        if (cache.containsKey(path)) {
            return cache.get(path);
        }

        String name = null;
        try {
            Resource res = resolver.getResource(path);
            if (res != null) {
                ValueMap vm = res.getValueMap();
                if (vm.containsKey("categoryName")) {
                    name = vm.get("categoryName", String.class);
                } else if (vm.containsKey("propertyName")) {
                    name = vm.get("propertyName", String.class);
                }
            }
        } catch (Exception e) {
            LOG.warn("Unable to resolve display name for {}", path, e);
        }

        cache.put(path, name);
        return name;
    }
}
