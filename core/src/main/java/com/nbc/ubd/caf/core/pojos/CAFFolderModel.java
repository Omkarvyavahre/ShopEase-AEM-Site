package com.nbc.ubd.caf.core.pojos;

import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ValueMap;
import org.osgi.annotation.versioning.ProviderType;

import javax.jcr.Node;

@ProviderType
public interface CAFFolderModel {

	String OVERRIDE_RESOURCE = "overrideAsset";

	Resource getResource();

	String getPath();

	default Node getAsset() {
		return this.getResource().adaptTo(Node.class);
	}

	void setPath(String path);

	default String getUrl() {
		return this.getPath();
	}

	String getName();

	String getTitle();

	void setTitle(String title);

	String getThumbnail();

	void setThumbnail(String thumbnail);

	String getSearchPageUrl();

	ValueMap getProperties();
}
