package com.nbc.ubd.caf.core.models.impl;

import com.adobe.aem.commons.assetshare.components.actions.ActionHelper;
import com.adobe.aem.commons.assetshare.content.AssetModel;
import com.adobe.cq.export.json.ComponentExporter;
import com.nbc.ubd.caf.core.models.ASCCustomCollection;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.models.annotations.Exporter;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collection;

@Model(adaptables = { SlingHttpServletRequest.class }, adapters = { ASCCustomCollection.class,
		ComponentExporter.class }, resourceType = { "asset-share-commons/components/modals/assetsharecollections" })
@Exporter(name = "jackson", extensions = { "json" })
public class ASCCustomCollectionImpl implements ASCCustomCollection, ComponentExporter {
	protected static final String RESOURCE_TYPE = "asset-share-commons/components/modals/assetsharecollections";

	@Self
	@Required
	private SlingHttpServletRequest request;

	@OSGiService
	@Required
	private ActionHelper actionHelper;

	private Collection<AssetModel> assets = new ArrayList<>();

	private Collection<String> paths = new ArrayList<>();

	@PostConstruct
	protected void init() {
		this.assets = this.actionHelper.getAssetsFromQueryParameter(this.request, "path");
		if (this.assets.isEmpty())
			this.assets = this.actionHelper.getPlaceholderAsset(this.request);

		for (AssetModel asset : this.assets)
			this.paths.add(asset.getPath());
	}

	public Collection<AssetModel> getAssets() {
		return new ArrayList<>(this.assets);
	}

	public Collection<String> getPaths() {
		return new ArrayList<>(this.paths);
	}

	public String getExportedType() {
		return "asset-share-commons/components/modals/assetsharecollections";
	}

}
