package com.nbc.ubd.caf.core.pojos.impl;

import com.adobe.aem.commons.assetshare.content.properties.ComputedProperties;
import com.adobe.aem.commons.assetshare.util.UrlUtil;
import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.pojos.CAFFolderModel;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.wrappers.ValueMapDecorator;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Optional;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;

import javax.annotation.PostConstruct;
import javax.jcr.Node;
import javax.jcr.RepositoryException;
import java.util.HashMap;

@Model(
		adaptables = {SlingHttpServletRequest.class, Resource.class},
		adapters = {CAFFolderModel.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL
)
public class CAFFolderModelImpl implements CAFFolderModel {
	@Self
	private SlingHttpServletRequest request;
	@Self
	@Optional
	private Resource resource;
	@OSGiService
	@Required
	private ComputedProperties computedProperties;
	private ValueMap properties;
	private Node folderNode;
	private String thumbnail;
	private String title;
	private String searchPageUrl;
	private String path;

	public CAFFolderModelImpl() {
	}

	@PostConstruct
	public void init() {
		if (this.request != null) {
			this.resource = this.request.getResource();
			this.folderNode = this.resource.adaptTo(Node.class);
			if (null != folderNode) {

				// set title
				this.title = this.getName();
				try {
					if (folderNode.hasProperty("jcr:content/jcr:title")) {
						this.title = folderNode.getProperty("jcr:content/jcr:title").getString();
					} else if (folderNode.hasProperty(JcrConstants.JCR_TITLE)) {
						this.title = folderNode.getProperty(JcrConstants.JCR_TITLE).getString();
					}
				} catch (RepositoryException ignored) {
				}

				this.thumbnail = CAFUtils.getFolderThumbnailUrl(this.resource);

				this.properties = this.getProperties();
				this.searchPageUrl = this.getSearchPageUrl();
			}
		} else if (this.resource != null) {
			this.folderNode = this.resource.adaptTo(Node.class);
		}
	}

	public Resource getResource() {
		return this.resource;
	}

	public String getPath() {
		String path = "";
		if (StringUtils.isEmpty(this.path)) {
			try {
				path = this.folderNode.getPath();
			} catch (RepositoryException ignored) {

			}
		} else {
			path = this.path;
		}
		return path;
	}

	@Override
	public void setPath(String path) {
		this.path = path;
	}

	public String getUrl() {
		return UrlUtil.escape(this.getPath());
	}

	public Node getAsset() {
		return this.folderNode;
	}

	public String getName() {
		String name = "";
		try {
			name = this.folderNode.getName();
		} catch (RepositoryException ignored) {

		}
		return name;
	}

	public String getTitle() {
		return this.title;
	}

	@Override
	public void setTitle(String title) {
		this.title = title;
	}

	public String getThumbnail() {
		return this.thumbnail;
	}

	@Override
	public void setThumbnail(String thumbnail) {
		this.thumbnail = thumbnail;
	}

	public String getSearchPageUrl() {
		return this.request.getRequestURI().replace(".results.html", ".html").replace(".html", "/search.html?paths=");
	}

	public ValueMap getProperties() {
		if (null == this.properties) {
			this.properties = new ValueMapDecorator(new HashMap<>());

			if (null != this.resource) {
				Resource metadataResource = this.resource.getChild("jcr:content/metadata");
				if (null != metadataResource) {
					this.properties = metadataResource.getValueMap();
				}
			}
		}

		return this.properties;
	}
}
