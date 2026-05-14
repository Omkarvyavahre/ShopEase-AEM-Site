package com.nbc.ubd.caf.core.jobs;

import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.AEMDirectUploadService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Session;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFImportAssetJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "Import Placeholder Asset Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_IMPORT_PLACEHOLDER_ASSET})
public class AddPlaceHolderAssetConsumerJob implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient Replicator replicator;

    @Reference
    private transient AEMDirectUploadService uploadService;

    @Override
    public JobResult process(Job job) {

        logger.info("in Import Placeholder Asset Job Consumer");

        String assetPath = job.getProperty("path", String.class);
        String replicate = job.getProperty("replicate", String.class);

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

            String assetFolder = StringUtils.substringBeforeLast(assetPath, "/");
            String filename = StringUtils.substringAfterLast(assetPath, "/");
            String imageUrl = "https://caf-watermarking-api.azurewebsites.net/api/get-placeholder-image?filename=" + filename;
            filename = filename + "-cph.png";

            String newPathAndFilename = assetFolder + CAFConstants.BACKSLASH + filename;

            Resource resource = serviceResourceResolver.getResource(newPathAndFilename);

            if (null == resource) {
                URL url = new URL(imageUrl);
                try (InputStream is = url.openStream()) {
                    writeToDam(is, newPathAndFilename, replicate, serviceResourceResolver);
                }
            }

        } catch (ReplicationException | IOException e) {
            logger.error("error", e);
        }


        return JobResult.OK;
    }

    private void writeToDam(InputStream is,
                            String pathAndFileName,
                            String replicate,
                            ResourceResolver resolver) throws ReplicationException, IOException {

        final boolean doReplicate = "true".equalsIgnoreCase(replicate);

        Session session = resolver.adaptTo(Session.class);
        if (session == null) {
            throw new IllegalStateException("JCR Session is null; cannot upload.");
        }

        // Uses Direct Binary Upload under the hood
        uploadService.UploadAsset(is, pathAndFileName, doReplicate, session);

        if (!StringUtils.isEmpty(replicate) && replicate.equalsIgnoreCase("true")) {
            replicator.replicate(resolver.adaptTo(Session.class), ReplicationActionType.ACTIVATE, pathAndFileName);
        }
    }
}