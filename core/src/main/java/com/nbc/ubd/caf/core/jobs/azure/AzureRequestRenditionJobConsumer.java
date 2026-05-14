package com.nbc.ubd.caf.core.jobs.azure;

import com.adobe.granite.asset.api.Asset;
import com.day.cq.commons.Externalizer;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureRenditions.AzureRenditionModel;
import com.nbc.ubd.caf.core.pojos.AzureRenditions.AzureRenditionsModel;
import com.nbc.ubd.caf.core.pojos.WatermarkInfo;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicBoolean;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFAzureRequestRenditionJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + "=Request a rendition from Azure job consumer", JobConsumer.PROPERTY_TOPICS + "=" + CAFConstants.TOPIC_AZURE_REQUEST_RENDITIONS})
public class AzureRequestRenditionJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Reference
    private transient Externalizer externalizer;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        logger.debug("azure renditions job started");

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            String assetPath = (String) job.getProperty(CAFConstants.NODE_PATH);
            String strRenditionType = null;

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                Resource assetResource = serviceResourceResolver.getResource(assetPath);

                if (null == assetResource) {
                    logger.error("Could not find asset '{}'. Canceling job.", assetPath);
                    return JobResult.CANCEL;
                } else {
                    Asset asset = assetResource.adaptTo(Asset.class);

                    if (null == asset) {
                        logger.error("Could not adapt to an asset from retrieved resource '{}'. Canceling job.", assetPath);
                        return JobResult.CANCEL;
                    } else {

                        logger.info("preparing to send to Azure");

                        AzureRenditionsModel renditionsRequest = new AzureRenditionsModel();

                        URL oAssetUrl = new URL(externalizer.authorLink(serviceResourceResolver, assetPath));
                        String hostname = oAssetUrl.getHost();
                        String assetUrl = oAssetUrl.toString();

                        Collection<AzureRenditionModel> coll = new ArrayList<>();

                        boolean hasWatermarking = false;

                        Resource metadataResource = serviceResourceResolver.getResource(assetPath
                                + CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA);
                        if (null != metadataResource) {
                            ValueMap metadata = metadataResource.getValueMap();

                            // check page level
                            if (metadata.containsKey(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL)) {
                                String pageLevel = metadata.get(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL, String.class);
                                hasWatermarking = StringUtils.isNotEmpty(pageLevel) && pageLevel.equalsIgnoreCase("yes");
                            }

                            // check image level
                            if (!hasWatermarking && metadata.containsKey(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL)) {
                                String imageLevel = metadata.get(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL, String.class);
                                hasWatermarking = StringUtils.isNotEmpty(imageLevel) && imageLevel.equalsIgnoreCase("yes");
                            }

                            // check recursively
                            if (!hasWatermarking) {
                                WatermarkInfo wmi = CAFUtils.Watermarking.getAdministrativeWatermarkingInfoForSingleAsset(assetPath, serviceResourceResolver);
                                hasWatermarking = wmi.isWatermarkRequired();
                            }
                        }

                        if (assetPath.toLowerCase().endsWith(".key")) {
                            // if a keynote file with watermarking, get first slide
                            if (hasWatermarking) {
                                strRenditionType = CAFConstants.RENDITION_TYPES.PDF_FROM_KEYNOTE_FIRST_SLIDE.name();
                            } else {
                                strRenditionType = CAFConstants.RENDITION_TYPES.PDF_FROM_KEYNOTE_FULL.name();
                            }
                        }

                        // do custom renditions for ppt/pptx files greater than 100MB
                        else if (assetPath.toLowerCase().endsWith(".ppt") || assetPath.toLowerCase().endsWith(".pptx")) {
                            if (asset.getRendition(CAFConstants.ORIGINAL).getSize() > 100 * 1024 * 1024) {
                                if (hasWatermarking) {
                                    strRenditionType = CAFConstants.RENDITION_TYPES.PDF_FROM_PPTX_FIRST_SLIDE.name();
                                } else {
                                    strRenditionType = CAFConstants.RENDITION_TYPES.PDF_FROM_PPTX_FULL.name();
                                }
                            }
                        }

                        if (StringUtils.isEmpty(strRenditionType)) {
                            logger.debug("no custom renditions needed. exiting job");
                            return JobResult.OK;
                        }

                        String[] strRenditionTypes = strRenditionType.split(",");
                        for (String renditionType : strRenditionTypes) {
                            for (CAFConstants.RENDITION_TYPES enumRenditionType : CAFConstants.RENDITION_TYPES.values()) {
                                if (enumRenditionType.name().equalsIgnoreCase(renditionType.trim())) {

                                    AzureRenditionModel renditionRequest = new AzureRenditionModel();
                                    renditionRequest.setRenditionType(enumRenditionType);
                                    renditionRequest.setHost(hostname);
                                    renditionRequest.setAssetUrl(assetUrl);
                                    renditionRequest.setAssetPath(assetPath);
                                    renditionRequest.setFileName(StringUtils.substringAfterLast(assetPath, "/"));

                                    boolean isValid = false;

                                    switch (enumRenditionType) {
                                        case PDF_FROM_KEYNOTE_FIRST_SLIDE:
                                        case PDF_FROM_KEYNOTE_FULL:
                                            isValid = assetPath.toLowerCase().endsWith(".key");
                                            break;
                                        case PDF_FROM_PPTX_FIRST_SLIDE:
                                        case PDF_FROM_PPTX_FULL:
                                            isValid = assetPath.toLowerCase().endsWith(".ppt")
                                                    || assetPath.toLowerCase().endsWith(".pptx");
                                            break;
                                        default:
                                            break;
                                    }

                                    if (isValid) {
                                        coll.add(renditionRequest);
                                    }

                                    break;
                                }
                            }
                        }

                        if (coll.isEmpty()) {
                            return JobResult.CANCEL;
                        } else {
                            renditionsRequest.setRenditions(coll);

                            logger.info("calling azure to get renditions for {}", assetPath);
                            AtomicBoolean success = new AtomicBoolean(false);
                            try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
                                final String azureRenditionsUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_request_renditions_uri();
                                final String azureCode = azureFunctionsConfig.getAzure_key();
                                final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

                                HttpPost httpPost = new HttpPost(azureRenditionsUrl);
                                httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                                httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
                                httpPost.setHeader(azureKeyHeader, azureCode);

                                Gson gson = new GsonBuilder()
                                        .setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();
                                String payload = gson.toJson(renditionsRequest);
                                HttpEntity stringEntity = new StringEntity(payload, ContentType.APPLICATION_JSON);
                                httpPost.setEntity(stringEntity);

                                httpClient.execute(httpPost, response -> {
                                    logger.info(response.getStatusLine().toString());
                                    if ((response.getStatusLine().getStatusCode() == HttpStatus.SC_OK)) {
                                        success.set(true);
                                    } else {
                                        logger.error("unsuccessful sending azure renditions request to {}", azureRenditionsUrl);
                                        logger.error("reason: {}", response.getStatusLine().getReasonPhrase());
                                    }
                                    return response;
                                });

                            } catch (IOException | RuntimeException e) {
                                String msg = "An error occurred posting to author creating a new user registration node";
                                logger.error(msg, e);
                                return JobResult.FAILED;
                            }

                            if (!success.get()) {
                                return JobResult.FAILED;
                            }

                        }
                    }
                }
            } catch (IOException e) {
                logger.error(e.getMessage(), e);
                return JobResult.FAILED;
            }
        }

        logger.debug("Job OK");

        return JobResult.OK;
    }
}