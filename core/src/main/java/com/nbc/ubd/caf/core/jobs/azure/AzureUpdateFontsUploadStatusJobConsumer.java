package com.nbc.ubd.caf.core.jobs.azure;

import com.adobe.xfa.ut.StringUtils;
import com.day.cq.dam.api.Asset;
import com.day.cq.dam.commons.util.DamUtil;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.ModifiableValueMap;
import org.apache.sling.api.resource.PersistenceException;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFAzureUpdateFontsUploadStatusJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + "=Update Fonts Upload Status from Azure job consumer", JobConsumer.PROPERTY_TOPICS + "=" + CAFConstants.TOPIC_AZURE_UPDATE_FONTS_UPLOAD_STATUS})
public class AzureUpdateFontsUploadStatusJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            final String assetPath = (String) job.getProperty(CAFConstants.NODE_PATH);
            final String updateType = (String) job.getProperty(CAFConstants.UPDATE_TYPE);

            if (StringUtils.isEmpty(assetPath) || StringUtils.isEmpty(updateType)) {
                logger.error("Could not retrieve asset path or update type");
                return JobResult.CANCEL;
            }

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {
                Resource metadataRes = serviceResourceResolver.getResource(assetPath
                        + CAFConstants.BACKSLASH
                        + CAFConstants.JCR_CONTENT_METADATA);
                if (metadataRes == null || !DamUtil.isMetadataRes(metadataRes)) {
                    return JobResult.CANCEL;
                }

                Asset asset = DamUtil.resolveToAsset(metadataRes);
                if (asset == null) {
                    return JobResult.CANCEL;
                }

                // Azure call succeeded: set caf:font-uploaded-to-azure = true on metadata
                try {
                    ModifiableValueMap mvm = metadataRes.adaptTo(ModifiableValueMap.class);
                    if (mvm == null) {
                        logger.error("Could not adapt metadata to ModifiableValueMap for {}", metadataRes.getPath());
                        return JobResult.FAILED;
                    }

                    String AZURE_FUNCTIONS = "azure-functions";
                    if (updateType.equals(AZURE_FUNCTIONS)) {
                        mvm.put(CAFConstants.FONT_UPLOADED_AZF_PROP, true);
                    }
                    else if (updateType.equals("azure-vm")) {
                        mvm.put(CAFConstants.FONT_UPLOADED_AZVM_PROP, true);
                    }

                    metadataRes.getResourceResolver().commit();
                    logger.info("Set {}=true on {}",
                            updateType.equals(AZURE_FUNCTIONS)
                                    ? CAFConstants.FONT_UPLOADED_AZF_PROP
                                    : CAFConstants.FONT_UPLOADED_AZVM_PROP,
                            metadataRes.getPath());
                } catch (PersistenceException pe) {
                    logger.error("Failed to commit caf:font-uploaded-to-azure on {}", asset.getPath(), pe);
                    return JobResult.FAILED;
                }
                logger.debug("Job OK");
            } catch (Exception e) {
                logger.error("error getting asset or metadata for {}", assetPath, e);
            }
        }

        return JobResult.OK;
    }
}
