package com.nbc.ubd.caf.core.models;

import com.adobe.cq.wcm.core.components.models.PdfViewer;
import com.nbc.ubd.caf.core.config.DirectURLAccessConfig;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.experimental.Delegate;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.Via;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;
import org.apache.sling.models.annotations.via.ResourceSuperType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

@Model(
        adaptables = {Resource.class, SlingHttpServletRequest.class},
        adapters = PdfViewer.class, // Adapts to the CC model interface
        resourceType = CustomPdfViewer.RESOURCE_TYPE, // Maps to CAF component, not the CC component
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL // No properties? No problem!
)
public class CustomPdfViewer implements PdfViewer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());
    protected static final String RESOURCE_TYPE = "caf/components/pdfviewer";

    @Self // Indicates that we are resolving the current resource
    @Via(type = ResourceSuperType.class) // Resolve not as this model, but as the model of our supertype (ie: CC Image)
    @Delegate(excludes = DelegationExclusion.class)
    // Delegate all our methods to the CC PdfViewer except those defined below
    private PdfViewer original;

    @SlingObject
    protected SlingHttpServletRequest request;

    @Inject
    @Required
    private transient DirectURLAccessConfig directURLAccessConfig;

    @ValueMapValue
    private String documentPathFromUrl;

    @ValueMapValue
    protected String documentPath; // use this format, from the overridden method name, to get current value in this variable automatically

    private boolean isHideViewer;

    @PostConstruct
    protected void init() {
        this.isHideViewer = DoPdfWatermarkCheckIfEnabled();
    }

    @Override
    public String getDocumentPath() {
        final String prefix = "/content";
        final String pdf = "pdf";
        final String html = "html";

        String uri = request.getRequestURI();
        if (uri.contains(prefix)) {
            documentPathFromUrl = prefix + StringUtils.substringAfterLast(uri, prefix);
            logger.debug("documentPathFromUrl from uri: {}", documentPathFromUrl);

            if (StringUtils.isEmpty(documentPathFromUrl)) {
                logger.debug("documentPathFromUrl is null");
            }
            else {
                try {
                    documentPathFromUrl = URLDecoder.decode(documentPathFromUrl, StandardCharsets.UTF_8.name());
                } catch (UnsupportedEncodingException e) {
                    logger.error("cannot decode documentPathFromUrl " + documentPathFromUrl, e);
                    return null;
                }
                logger.debug("decoded documentPathFromUrl is {}", documentPathFromUrl);
                String extension = StringUtils.substringAfterLast(documentPathFromUrl, ".");
                if (StringUtils.isEmpty(extension)) {
                    logger.debug("extension is null");
                } else if (extension.equalsIgnoreCase(html)) {
                    logger.debug("extension is {}", html);
                } else if (extension.equalsIgnoreCase(pdf)) {
                    logger.debug("extension is {}", pdf);
                    return documentPathFromUrl;
                } else {
                    // determine if a pdf rendition exists
                    logger.debug("getting derivedPath");
                    Resource resource = request.getResourceResolver().getResource(documentPathFromUrl);
                    if (null == resource) {
                        logger.warn("cannot get resource for path: {}", documentPathFromUrl);
                    } else {
                        String derivedPath = CAFUtils.getPdfRenditionPath(resource, logger);
                        logger.debug("derived path: {}", derivedPath);
                        return derivedPath;
                    }
                }
            }
        }

        return null;
    }

    @Override
    public String getDocumentFileName() {
        if (documentPathFromUrl != null) {
            String filename = StringUtils.substringAfterLast(documentPathFromUrl, "/");
            try {
                filename = URLDecoder.decode(filename, StandardCharsets.UTF_8.name());
                logger.debug("getDocumentFileName() filename: {}", filename);
            } catch (UnsupportedEncodingException e) {
                logger.error("error processing", e);
            }

            return filename;
        }
        return null;
    }

    private interface DelegationExclusion { // Here we define the methods we want to override
        String getDocumentPath(); // Override the method which determines the asset path
        String getDocumentFileName(); // Override the method which determines the filename
    }

    private boolean DoPdfWatermarkCheckIfEnabled() {
        if (directURLAccessConfig.isPdf_watermark_check_enabled()) {
            return CAFUtils.Watermarking.WatermarkRequired(getDocumentPath(), request.getResourceResolver());
        }
        else {
            return false;
        }
    }

    public boolean isHideViewer() {
        return isHideViewer;
    }
}