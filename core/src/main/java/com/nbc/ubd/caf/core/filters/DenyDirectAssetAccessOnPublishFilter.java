package com.nbc.ubd.caf.core.filters;

import com.adobe.aem.commons.assetshare.configuration.AssetDetailsResolver;
import com.day.cq.dam.api.Asset;
import com.nbc.ubd.caf.core.config.DirectURLAccessConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.engine.EngineConstants;
import org.apache.sling.models.factory.ModelFactory;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.propertytypes.ServiceDescription;
import org.osgi.service.component.propertytypes.ServiceRanking;
import org.osgi.service.component.propertytypes.ServiceVendor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.*;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Servlet filter component that denies access to URLs containing /content/dam/caf/en.
 */
@Component(service = Filter.class,
        property = {
                EngineConstants.SLING_FILTER_SCOPE + "=" + EngineConstants.FILTER_SCOPE_REQUEST,
        })
@ServiceDescription("Filter to deny access to /content/dam/caf/en")
@ServiceRanking(-700)
@ServiceVendor("Adobe")
public class DenyDirectAssetAccessOnPublishFilter implements Filter {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient DirectURLAccessConfig directURLAccessConfig;

    @Reference
    private transient AssetDetailsResolver assetDetailsResolver;

    @Reference
    private transient ModelFactory modelFactory;

    private static final Logger logger = LoggerFactory.getLogger(DenyDirectAssetAccessOnPublishFilter.class);
    private static final String BLOCKED_PATH = "/content/dam/caf/en";

    @Override
    public void doFilter(final ServletRequest request, final ServletResponse response,
                         final FilterChain filterChain) throws IOException, ServletException {

        if (runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {

            final SlingHttpServletRequest slingRequest = (SlingHttpServletRequest) request;
            String requestPath = slingRequest.getRequestURI();

            if (requestPath.contains(BLOCKED_PATH)) {

                List<String> ALLOWED_URI_PREFIXES = new ArrayList<>();
                ALLOWED_URI_PREFIXES.add("/content/asset-share-commons/");

                List<String> ALLOWED_URI_SUFFIXES = new ArrayList<>();
                ALLOWED_URI_SUFFIXES.add("/_jcr_content/manualThumbnail.jpg");
                ALLOWED_URI_SUFFIXES.add("/card/asset.rendition");
                ALLOWED_URI_SUFFIXES.add("/list/asset.rendition");
                ALLOWED_URI_SUFFIXES.add("/web/asset.rendition");

                ResourceResolver userResourceResolver = slingRequest.getResourceResolver();

                boolean allowed = isAllowed(ALLOWED_URI_PREFIXES, requestPath, ALLOWED_URI_SUFFIXES, userResourceResolver);

                if (!allowed) {
                    String userId = userResourceResolver.getUserID();

                    logger.warn("Access denied to restricted path on a publish instance for user {}: {}", userId, requestPath);
                    HttpServletResponse httpServletResponse = (HttpServletResponse) response;
                    httpServletResponse.sendError(HttpServletResponse.SC_FORBIDDEN, "Access to this resource is denied.");
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isAllowed(List<String> ALLOWED_URI_PREFIXES, String requestPath, List<String> ALLOWED_URI_SUFFIXES, ResourceResolver userResourceResolver) {

        for (String allowed_uri_prefix : ALLOWED_URI_PREFIXES) {
            if (requestPath.startsWith(allowed_uri_prefix)) {
                return true;
            }
        }

        for (String allowed_uri_suffix : ALLOWED_URI_SUFFIXES) {
            if (requestPath.endsWith(allowed_uri_suffix)) {
                return true;
            }
        }

        // account for details page renditions that end with uri's such as _jcr_content/renditions/cq5dam.web.1280.1280.jpeg
        if (requestPath.contains("/_jcr_content/") || requestPath.contains("/jcr:content/")) {
            String[] pathParts = requestPath.split("/");

            if (pathParts.length >= 7) {
                String jcrContentPart = pathParts[pathParts.length - 3];
                if (jcrContentPart.equals("_jcr_content") || jcrContentPart.equals("jcr:content")) {
                    if (pathParts[pathParts.length - 2].equals("renditions")) {

                        String filename = pathParts[pathParts.length - 1];
                        // prevent access to original renditions
                        if (filename.startsWith("cq5dam.") && !filename.contains(".original.")) {
                            return true;
                        }
                    }
                }
            }
        }


        // allow audio files
        // Retrieve the MIME type of the asset if the request path points to a DAM asset
        final String originalRenditionSuffix = ".renditions/original/asset.rendition";
        if (requestPath.contains(originalRenditionSuffix)) {
            Resource assetResource = userResourceResolver.getResource(requestPath.replaceAll(originalRenditionSuffix, ""));

            if (assetResource != null) {
                Asset asset = assetResource.adaptTo(Asset.class);
                if (asset != null && StringUtils.isNotEmpty(asset.getMimeType())) {
                    if (asset.getMimeType().toLowerCase().startsWith("audio")) {
                        return true;
                    }
                }
            }
        }

        // allow 3d files (never watermarked)
        String strThreeDExtensions = "3d|3ds|dn|fbx|glb|gltf|mtl|obj|sbsar|stl|usdz";
        String[] threeDExtensions = strThreeDExtensions.split("\\|");
        for (String threeDExtension : threeDExtensions) {
            if (requestPath.toLowerCase().endsWith("." + threeDExtension)
                    || requestPath.toLowerCase().endsWith("." + threeDExtension + originalRenditionSuffix)) {
                return true;
            }
        }

        // allow movie extensions, only at .renditions/original/asset.rendition
        String strMovieExtensions = "mov|mp4|mpeg|mpg";
        String[] movieExtensions = strMovieExtensions.split("\\|");
        for (String movieExtension : movieExtensions) {
            if (requestPath.toLowerCase().endsWith("." + movieExtension + originalRenditionSuffix)) {
                if (directURLAccessConfig.isVideo_watermark_check_enabled()) {
                    // allow if watermark not required
                    return !CAFUtils.Watermarking.WatermarkRequired(requestPath.replaceAll(originalRenditionSuffix, ""), userResourceResolver);
                }
                else {
                    return true;
                }
            }
        }

        //handle pdf viewer requests
        if (requestPath.toLowerCase().endsWith(".pdf")
            || requestPath.toLowerCase().endsWith(".pdf" + originalRenditionSuffix)) {
            if (directURLAccessConfig.isPdf_watermark_check_enabled()) {
                // allow if watermark not required
                return !CAFUtils.Watermarking.WatermarkRequired(requestPath, userResourceResolver);
            }
            else {
                return true;
            }
        }

        // handle explicit direct download requests
        final String directDownloadSuffix = ".renditions/original/download/asset.rendition";
        if (requestPath.endsWith(directDownloadSuffix)) {
            return !CAFUtils.Watermarking.WatermarkRequired(requestPath.replaceAll(directDownloadSuffix, ""), userResourceResolver);
        }

        return false;
    }

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void destroy() {
    }
}
