package com.nbc.ubd.caf.core.jobs;

import com.day.cq.commons.Externalizer;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RequestDownloadServletConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.concurrent.atomic.AtomicBoolean;

@Component(service = JobConsumer.class,
        immediate = true, name="CAF_Watermarking_Auto_Retry_Consumer_Job",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Watermarking Auto Retry Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_DOWNLOADS_WATERMARKING_AUTO_RETRY})
public class WatermarkingDownloadsAutoRetryConsumerJob implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient Externalizer externalizer;

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Reference
    private transient RequestDownloadServletConfig requestDownloadServletConfig;

    @Override
    public JobResult process(Job job) {

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            if (requestDownloadServletConfig.isEnable_watermarking_retries()) {

                try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                    int minutes = requestDownloadServletConfig.getAuto_retry_minutes();

                    URI uri  = new URI(externalizer.publishLink(serviceResourceResolver, "/"));

                    JsonObject payloadObject = new JsonObject();
                    payloadObject.addProperty("host", uri.getHost());
                    payloadObject.addProperty("singlesOnly", false);
                    payloadObject.addProperty("bulkOnly", false);
                    payloadObject.addProperty("singlesOnly", false);
                    payloadObject.addProperty("numMinutes", minutes);

                    // call azure with the minutes and newIds vars
                    AtomicBoolean success = new AtomicBoolean(false);
                    try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
                        final String azureRenditionsUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_request_download_reprocessing_uri();
                        final String azureCode = azureFunctionsConfig.getAzure_key();
                        final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

                        HttpPost httpPost = new HttpPost(azureRenditionsUrl);
                        httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                        httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
                        httpPost.setHeader(azureKeyHeader, azureCode);

                        HttpEntity stringEntity = new StringEntity(payloadObject.getAsString(), ContentType.APPLICATION_JSON);
                        httpPost.setEntity(stringEntity);

                        httpClient.execute(httpPost, response -> {
                            logger.info(response.getStatusLine().toString());
                            if ((response.getStatusLine().getStatusCode() == HttpStatus.SC_OK)) {
                                success.set(true);
                            } else {
                                logger.error("unsuccessful request to {}", azureRenditionsUrl);
                                logger.error("reason: {}", response.getStatusLine().getReasonPhrase());
                            }
                            return response;
                        });

                    } catch (IOException | RuntimeException e) {
                        String msg = "An error occurred";
                        logger.error(msg, e);
                        return JobResult.FAILED;
                    }

                    if (!success.get()) {
                        return JobResult.FAILED;
                    }
                } catch (URISyntaxException e) {
                    logger.error("cannot get uri from externalizer return value");
                }
            }
        }

        return JobResult.OK;
    }
}