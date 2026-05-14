package com.nbc.ubd.caf.core.servlets.workfront.fusion;

import com.nbc.ubd.caf.core.config.WorkfrontFusionConfig;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.io.IOUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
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
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component(
        immediate = true,
        service = Servlet.class,
        property = {
                Constants.SERVICE_DESCRIPTION + "=CAF servlet to get comments from Workfront made for the Licensee",
                "service.ranking=1001"
        }
)
@SlingServletResourceTypes(
        resourceTypes = "caf/components/services/workfront/get-licensee-comments",
        methods = HttpConstants.METHOD_GET
)
public class GetLicenseeCommentsServlet extends SlingAllMethodsServlet {

    @Reference
    private transient WorkfrontFusionConfig workfrontFusionConfig;

    private static final Logger LOG = LoggerFactory.getLogger(GetLicenseeCommentsServlet.class);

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

            String queryUrl = workfrontFusionConfig.getWorkfront_host_url()
                            + "/attask/api/v" + workfrontFusionConfig.getWorkfront_api_version_number() + "/proj/search?fields=ID,name,updates:*"
                            + "&DE:email=" + URLEncoder.encode(userEmail, StandardCharsets.UTF_8);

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

            response.getWriter().write(jsonResponse);

        } catch (Exception e) {
            LOG.error("Error fetching submissions from Workfront", e);
            response.setStatus(500);
            response.getWriter().write("{\"error\":\"Internal server error while fetching submissions.\"}");
        }
    }
}