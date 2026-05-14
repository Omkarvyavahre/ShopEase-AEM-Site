package com.nbc.ubd.caf.core.jobs.azure;

import com.day.cq.commons.Externalizer;
import com.day.cq.dam.api.Asset;
import com.day.cq.dam.commons.util.DamUtil;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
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
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFAzureUpdateFontsJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + "=Update Fonts in Azure job consumer", JobConsumer.PROPERTY_TOPICS + "=" + CAFConstants.TOPIC_AZURE_UPDATE_FONTS})
public class AzureUpdateFontsJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient Externalizer externalizer;

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    private static final String ASSETTYPE_PROPERTY = "caf:assettype";

    @Override
    public JobResult process(Job job) {

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            final String assetPath = (String) job.getProperty(CAFConstants.NODE_PATH);

            if (!assetPath.endsWith("/metadata")) {
                return JobResult.CANCEL;
            }

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
                Resource metadataRes = serviceResourceResolver.getResource(assetPath);
                if (metadataRes == null || !DamUtil.isMetadataRes(metadataRes)) {
                    return JobResult.CANCEL;
                }

                Asset asset = DamUtil.resolveToAsset(metadataRes);
                if (asset == null) {
                    return JobResult.CANCEL;
                }

                final List<String> fontTags = List.of(
                        "caf-tags:asset-type/presentations-and-sales-materials/fonts",
                        "caf-tags:asset-type/elements/fonts"
                );

                boolean hasAnyExactAssettypeTag = hasAnyExactAssettypeTag(metadataRes, fontTags);
                if (hasAnyExactAssettypeTag) {
                    logger.info("Asset {} has at least one target font tag", asset.getPath());

                    Boolean isUploadedToAF = (Boolean) asset.getMetadata(CAFConstants.FONT_UPLOADED_AZF_PROP);
                    Boolean isUploadedToVM = (Boolean) asset.getMetadata(CAFConstants.FONT_UPLOADED_AZVM_PROP);
                    if (null != isUploadedToAF && null != isUploadedToVM && isUploadedToAF && isUploadedToVM) {
                        logger.info("Skipping Azure font upload for {} because {} and {} are already true.",
                                asset.getPath(), CAFConstants.FONT_UPLOADED_AZF_PROP, CAFConstants.FONT_UPLOADED_AZVM_PROP);
                        return JobResult.OK;
                    }

                    AtomicBoolean success = new AtomicBoolean(false);
                    try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
                        final String azureUpdateFontsURI = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_update_fonts_uri();
                        final String azureCode = azureFunctionsConfig.getAzure_key();
                        final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

                        HttpPost httpPost = new HttpPost(azureUpdateFontsURI);
                        httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                        httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
                        httpPost.setHeader(azureKeyHeader, azureCode);

                        final String assetUrl = externalizer.authorLink(serviceResourceResolver, "/") + asset.getPath().substring(1);
                        HttpEntity stringEntity = new StringEntity(assetUrl, ContentType.APPLICATION_JSON);
                        httpPost.setEntity(stringEntity);

                        httpClient.execute(httpPost, response -> {
                            logger.info(response.getStatusLine().toString());
                            if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
                                success.set(true);
                            } else {
                                logger.error("Unsuccessful sending azure update fonts request to {}", azureUpdateFontsURI);
                                logger.error("Reason: {}", response.getStatusLine().getReasonPhrase());
                            }
                            return response;
                        });

                    } catch (IOException | RuntimeException e) {
                        logger.error("An error occurred sending request to update azure fonts", e);
                        return JobResult.FAILED;
                    }

                    if (!success.get()) {
                        return JobResult.FAILED;
                    }
                }
                logger.debug("Job OK");
            }
            catch (Exception e) {
                logger.error("error getting asset or metadata for {}", assetPath, e);
            }
        }

        return JobResult.OK;
    }

    private boolean hasAnyExactAssettypeTag(Resource metadataRes, Collection<String> targetFontTags) {
        if (metadataRes == null || targetFontTags == null || targetFontTags.isEmpty()) return false;

        final ValueMap vm = metadataRes.getValueMap();

        // Try multi-valued first; Sling will often coerce a single value to a 1-element array.
        String[] values = vm.get(ASSETTYPE_PROPERTY, String[].class);

        // Fallback in case the converter did not coerce
        if (values == null) {
            String single = vm.get(ASSETTYPE_PROPERTY, String.class);
            if (single == null || single.isEmpty()) return false;
            values = new String[] { single };
        }

        // Build a set for O(1) lookups
        final Set<String> assetTypeSet = new HashSet<>(values.length * 2);
        for (String v : values) {
            if (v != null && !v.isEmpty()) {
                assetTypeSet.add(v);
            }
        }
        if (assetTypeSet.isEmpty()) return false;

        // Check intersection
        for (String candidate : targetFontTags) {
            if (candidate != null && assetTypeSet.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

}
