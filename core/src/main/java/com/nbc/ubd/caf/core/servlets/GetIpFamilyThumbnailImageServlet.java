package com.nbc.ubd.caf.core.servlets;

import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Binary;
import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

@Component(immediate = true, service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to return thumbnail images for ip families that the user may not have explicit access to.",
        "service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/get-ipfamily-thumbnail", methods = HttpConstants.METHOD_GET)
public class GetIpFamilyThumbnailImageServlet extends SlingSafeMethodsServlet {

    private static final long serialVersionUID = 1L;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doGet(final SlingHttpServletRequest request,
                         final SlingHttpServletResponse response) throws ServletException, IOException {

        logger.trace("Inside doGet() of {}", this.getClass().toString());

        String path = request.getParameter("path");

        OutputStream out = response.getOutputStream();

        if (!StringUtils.isEmpty(path)) {
            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                if (!path.startsWith(CAFConstants.CAF_DAM_ROOT + "/en/")) {
                    path = CAFConstants.CAF_DAM_ROOT + "/en/" + path;
                }
                
                Resource folderResource = serviceResourceResolver.getResource(path);
                if (null != folderResource) {

                    Resource metadataNodeResource = folderResource.getChild(CAFConstants.JCR_CONTENT_METADATA);
                    if (null != metadataNodeResource) {

                        // confirm that this is an ipfamily node for the home page
                        ValueMap valueMap = metadataNodeResource.getValueMap();
                        boolean showOnHomepage = false;
                        if (valueMap.containsKey(CAFConstants.CAF_PROPERTY_SHOW_ON_HOMEPAGE)) {
                            showOnHomepage = Boolean.TRUE.equals(valueMap.get(CAFConstants.CAF_PROPERTY_SHOW_ON_HOMEPAGE, Boolean.class));
                        }
                        String ipFamilyTagValue = CAFUtils.getStringFromValueMapStringArray(valueMap, CAFConstants.CAF_PROPERTY_IPFAMILY);
                        String propertyTagValue = CAFUtils.getStringFromValueMapStringArray(valueMap, CAFConstants.CAF_PROPERTY_PROPERTY);

                        if (showOnHomepage) {
                            if (!StringUtils.isEmpty(ipFamilyTagValue) && StringUtils.isEmpty(propertyTagValue)) {

                                Session adminSession = serviceResourceResolver.adaptTo(Session.class);
                                if (null != adminSession) {
                                    boolean isDefault = true;
                                    String thumbnailPath = "";
                                    Resource thumbnailResource = folderResource.getChild("jcr:content/manualThumbnail.jpg");

                                    if (null != thumbnailResource) {
                                        isDefault = false;
                                        thumbnailPath = thumbnailResource.getPath();
                                    }

                                    Node jcrnode;

                                    if (isDefault) {
                                        jcrnode = adminSession.getNode(CAFConstants.CAF_PLACEHOLDER_IMAGE_FOLDER_THUMBNAILS + "/jcr:content/renditions/original/jcr:content");
                                    } else {
                                        jcrnode = adminSession.getNode(thumbnailPath + "/jcr:content");
                                    }

                                    if (null != jcrnode) {
                                        Binary binary = jcrnode.getProperty(JcrConstants.JCR_DATA).getBinary();
                                        InputStream is = binary.getStream();

                                        int byteSize = (int) binary.getSize();

                                        response.setContentLength(byteSize);

                                        byte[] buffer = new byte[byteSize];
                                        for (int length = 0; (length = is.read(buffer)) > 0; ) {
                                            out.write(buffer, 0, length);
                                        }

                                        response.setContentType("image/jpg");

                                        out.flush();
                                        out.close();
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (RepositoryException e) {
                logger.error("error in servlet", e);
            }
        } else {
            return;
        }

        logger.trace("End of doGet() {}", this.getClass());
    }
}
