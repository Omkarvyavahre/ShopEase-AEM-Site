package com.nbc.ubd.caf.core.servlets;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureRequestIdsModel;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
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
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to update download request data in Azure",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/updatedownloaddata", methods = HttpConstants.METHOD_POST)
public class UpdateDownloadDataServlet extends SlingAllMethodsServlet {

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass());

		final String msgAttribute = CAFConstants.MSG;

		/* sample "assets" json input
			{
				"azureRequestId": "12345678910",
				"aemRequestId": "10987654321"
			}
		 */

		JsonObject returnObject = new JsonObject();

		Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
		JsonObject obj = reqInput.getLeft();
		if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
			return;
		}

        // confirm that the user has access to download the asset, and whether watermarking is required
        AzureRequestIdsModel ids = new Gson().fromJson(obj, AzureRequestIdsModel.class);

        if (null != ids && StringUtils.isNotEmpty(ids.getAemRequestId()) && StringUtils.isNotEmpty(ids.getAzureRequestId())) {

            // apply aem id
            try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
                final String azureDownloadsUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_update_download_id_uri();
                final String azureCode = azureFunctionsConfig.getAzure_key();
                final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

                HttpPost httpPost = new HttpPost(azureDownloadsUrl);
                httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
                httpPost.setHeader(azureKeyHeader, azureCode);

                Gson gson = new GsonBuilder()
                        .setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();
                String payload = gson.toJson(ids);
                HttpEntity stringEntity = new StringEntity(payload, ContentType.APPLICATION_JSON);
                httpPost.setEntity(stringEntity);

                httpClient.execute(httpPost, response -> {
                    if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
                        returnObject.addProperty(msgAttribute, "success");
                        resp.setStatus(HttpStatus.SC_OK);
                    } else {
                        String reason = response.getStatusLine().getReasonPhrase();
                        returnObject.addProperty(msgAttribute, reason);
                        resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
                        logger.error("error from Azure downloads service: {}", reason);
                    }
                    return response;
                });

            } catch (IOException | RuntimeException e) {
                String msg = "An error occurred posting to author creating a new user registration node";
                logger.error(msg, e);
                returnObject.addProperty(msgAttribute, msg);
                resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
            }
        }


        // return
		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {} servlet {}", this.getClass(), returnObject);
	}
}