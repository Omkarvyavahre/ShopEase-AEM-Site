package com.nbc.ubd.caf.core.models;

import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.WordUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.util.LinkedHashMap;

@Model(
        adaptables = {Resource.class, SlingHttpServletRequest.class},
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL // No properties? No problem!
)
public class AssetsBreadcrumbModel {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Self
    @Required
    private SlingHttpServletRequest request;

    LinkedHashMap<String, String> linksMap = new LinkedHashMap<>();

    @PostConstruct
    protected void init() {
        this.linksMap = getLinksRecursively();
    }

    private LinkedHashMap<String, String> getLinksRecursively() {

        LinkedHashMap<String, String> links = new LinkedHashMap<>();

        String assetPath = request.getRequestPathInfo().getSuffix();
        String currentUri = request.getRequestURI();

        if (!StringUtils.isEmpty(assetPath) && assetPath.contains(CAFConstants.CAF_DAM_ROOT)) {
            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
                Session userSession = request.getResourceResolver().adaptTo(Session.class);
                Resource adminResource = serviceResourceResolver.getResource(assetPath);
                if (null != adminResource) {
                    links = parsePathsRecursively(adminResource.getParent(), currentUri, links, userSession);
                    links = CAFUtils.reverseLinkedHashMap(links);
                }
            } catch (RepositoryException e) {
                logger.error("error", e);
            }
        }

        return links;
    }

    private LinkedHashMap<String, String> parsePathsRecursively(Resource adminResource, String currentUri, LinkedHashMap<String, String> linkedMap, Session userSession) throws RepositoryException {

        if (null != adminResource
                && !adminResource.getPath().equals(CAFConstants.CAF_DAM_ROOT + CAFConstants.BACKSLASH + "en/")
                && adminResource.getPath().contains(CAFConstants.CAF_DAM_ROOT + CAFConstants.BACKSLASH + "en/")) {
            String title = WordUtils.capitalizeFully(adminResource.getName());
            // handling odd scenario from Stage where folders without titles sometimes appeared blank
            if (StringUtils.isEmpty(title)) {
                title = adminResource.getName();
            }

            String path = adminResource.getPath();
            String link = "";

            if (userSession.hasPermission(path, Session.ACTION_READ)) {
                if (currentUri.contains("/details.html/")) {
                    link = StringUtils.substringBeforeLast(currentUri, "/details.html/");
                } else if (currentUri.contains("/details/")) {
                    link = StringUtils.substringBeforeLast(currentUri, "/details/");
                }
                link += "/search.html?paths="
                        + path;
            }

            Resource jcResource = adminResource.getChild(JcrConstants.JCR_CONTENT);
            if (null != jcResource) {
                Node jcNode = jcResource.adaptTo(Node.class);
                if (null != jcNode) {
                    if (jcNode.hasProperty(JcrConstants.JCR_TITLE)) {
                        title = jcNode.getProperty(JcrConstants.JCR_TITLE).getString();
                    }
                }
            }
            linkedMap.put(title, link);

            linkedMap = parsePathsRecursively(adminResource.getParent(), currentUri, linkedMap, userSession);
        }

        return linkedMap;
    }

    public LinkedHashMap<String, String> getLinksMap() {
        return this.linksMap;
    }
}