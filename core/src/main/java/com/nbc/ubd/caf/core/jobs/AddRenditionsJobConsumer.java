package com.nbc.ubd.caf.core.jobs;

import com.adobe.granite.activitystreams.JsonConstants;
import com.adobe.granite.asset.api.Asset;
import com.adobe.granite.asset.api.RenditionHandler;
import com.day.cq.commons.ImageResource;
import com.day.cq.commons.servlets.AbstractCommandServlet;
import com.day.cq.dam.api.DamConstants;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFAddRenditionJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + "=Add rendition job consumer", JobConsumer.PROPERTY_TOPICS + "=" + CAFConstants.TOPIC_RENDITION_JOB})
public class AddRenditionsJobConsumer implements JobConsumer {

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public JobResult process(Job job) {

        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            String path = (String) job.getProperty(AbstractCommandServlet.PATH_PARAM);
            String sasUrl = (String) job.getProperty(JsonConstants.PROPERTY_URL);
            String mimeType = (String) job.getProperty(CAFConstants.MIME_TYPE);
            String extensionWithDot = (String) job.getProperty(CAFConstants.EXTENSION);

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE)) {

                Resource assetResource = serviceResourceResolver.getResource(path);

;                if (null != assetResource) {
                    Asset asset = assetResource.adaptTo(Asset.class);

                    if (null != asset) {

                        URL url = new URL(sasUrl.replaceAll(" ", "%20"));

                        try (InputStream is = url.openStream()) {

                            final Map<String, Object> map = new HashMap<>();
                            map.put(RenditionHandler.PROPERTY_RENDITION_MIME_TYPE, mimeType);

                            String renditionNodeName = "";
                            long width = (long) job.getProperty(ImageResource.PN_WIDTH);
                            long height =(long) job.getProperty(ImageResource.PN_HEIGHT);

                            switch (extensionWithDot) {
                                case ".jpg":
                                case ".jpeg":
                                    renditionNodeName = DamConstants.PREFIX_ASSET_WEB
                                            + CAFConstants.DOT
                                            + width
                                            + CAFConstants.DOT
                                            + height
                                            + extensionWithDot;
                                    break;
                                case ".pdf":
                                    renditionNodeName = "cq5dam.preview.pdf";
                                    break;
                                default:
                                    break;
                            }

                            asset.setRendition(renditionNodeName, is, map);

                            Session session = serviceResourceResolver.adaptTo(Session.class);
                            if (null!= session) {
                                session.refresh(true);
                                session.save();
                            }

                        }
                        catch (IOException ioe) {
                            logger.error("error", ioe);
                        }
                    }
                }
            } catch (RepositoryException | IOException e) {
                logger.error("error", e);
                return JobResult.FAILED;
            }
        }

        logger.debug("Job OK");

        return JobResult.OK;
    }
}