package com.nbc.ubd.caf.core.config.impl;

import com.adobe.aem.commons.assetshare.components.actions.share.ShareService;
import com.adobe.aem.commons.assetshare.util.ForcedInheritanceValueMapWrapper;
import com.adobe.aem.commons.assetshare.util.RequireAem;
import com.adobe.granite.contexthub.api.ContextHub;
import com.day.cq.commons.inherit.HierarchyNodeInheritanceValueMap;
import com.day.cq.commons.inherit.InheritanceValueMap;
import com.day.cq.wcm.api.Page;
import com.day.cq.wcm.api.PageManager;
import com.day.cq.wcm.api.components.ComponentContext;
import com.day.cq.wcm.commons.WCMUtils;
import com.nbc.ubd.caf.core.config.ASCCustomConfig;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceUtil;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.featureflags.Features;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.InjectionStrategy;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.factory.ModelFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.servlet.ServletRequest;
import javax.servlet.http.HttpServletRequest;
import java.util.Locale;

@Model(adaptables = { SlingHttpServletRequest.class }, adapters = { ASCCustomConfig.class })
public class ASCCustomConfigImpl implements ASCCustomConfig {

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	public static final String NODE_NAME = "config";

	private static final String HTML_EXTENSION = ".html";

	private static final String[] rootResourceTypes = new String[]{
			"asset-share-commons/components/structure/search-page"};

	private static final String SCENE7_FEATURE_FLAG = "com.adobe.dam.asset.scene7.feature.flag";

	private static final String DEFAULT_VIEW_SELECTOR = "partial";

	private static final String PN_VIEW_SELECTOR = "config/actions/viewSelector";

	private static final String PN_LICENSE_ENABLED = "config/actions/license/enabled";

	private static final String PN_LICENSE_AGREEMENT_VIEW_PATH = "config/actions/license/path";

	private static final String PN_DOWNLOAD_ENABLED = "config/actions/download/enabled";

	private static final String PN_DOWNLOAD_VIEW_PATH = "config/actions/download/path";

	private static final String PN_DOWNLOADS_VIEW_PATH = "config/actions/downloads/path";

	private static final String PN_CART_ENABLED = "config/actions/cart/enabled";

	private static final String PN_CART_VIEW_PATH = "config/actions/cart/path";

	private static final String PN_Terms_PATH = "config/actions/termsandconditions/path";

	private static final String PN_SHARE_ENABLED = "config/actions/share/enabled";

	private static final String PN_SHARE_VIEW_PATH = "config/actions/share/path";

	private static final String PN_DEFAULT_ASSET_DETAILS_PATH = "config/asset-details/defaultPath";

	private static final String PN_ASSET_DETAILS_SELECTOR = "config/asset-details/selector";

	public static final String PN_PLACEHOLDER_ASSET_PATH = "config/asset-details/placeholderPath";

	public static final String PN_ASSET_REFERENCE_BY_ID = "config/asset-details/assetReferenceById";

	private static final String PN_ASSET_SHARE_COLLECTIONS_ENABLED = "config/actions/assetshare-collections/enabled";

	private static final String PN_ASSET_SHARE_CCOLLECTIONS_PATH = "config/actions/assetshare-collections/path";

	@Self
	@Required
	private SlingHttpServletRequest request;

	@OSGiService
	@Required
	private ModelFactory modelFactory;

	@OSGiService
	@Required
	private RequireAem requireAem;

	@OSGiService(injectionStrategy = InjectionStrategy.OPTIONAL)
	private ShareService shareService;

	@SlingObject
	@Required
	private Resource requestResource;

	@OSGiService
	@Required
	private Features features;

	@OSGiService
	private ContextHub contextHub;

	private Page currentPage;

	private ValueMap properties;

	private String viewSelector;

	private String rootPath;

	@PostConstruct
	protected void init() {
		ComponentContext componentContext = WCMUtils.getComponentContext((ServletRequest) this.request);
		Resource pageResource = this.requestResource;
		if (componentContext != null && componentContext.getPage() != null)
			pageResource = componentContext.getPage().getContentResource();
		PageManager pageManager = (PageManager) pageResource.getResourceResolver().adaptTo(PageManager.class);
		this.currentPage = pageManager.getContainingPage(pageResource);
		this.properties = (ValueMap) new ForcedInheritanceValueMapWrapper(
				(InheritanceValueMap) new HierarchyNodeInheritanceValueMap(this.currentPage.getContentResource()));
		this.viewSelector = (String) this.properties.get("config/actions/viewSelector", "partial");
		this.rootPath = getRootPath(this.currentPage);
	}

	public SlingHttpServletRequest getRequest() {
		return this.request;
	}

	public ResourceResolver getResourceResolver() {
		return this.request.getResourceResolver();
	}

	public ValueMap getProperties() {
		return this.properties;
	}

	public Locale getLocale() {
		if (this.currentPage != null)
			return this.currentPage.getLanguage(false);
		return Locale.getDefault();
	}

	public String getDownloadActionUrl() {
		String path = (String) this.properties.get("config/actions/download/path", this.rootPath + "/actions/download")
				+ "." + this.viewSelector + ".html";
		return pathResolves(path) ? path : null;
	}

	public String getDownloadsActionUrl() {
		String path = (String) this.properties.get("config/actions/downloads/path",
				this.rootPath + "/actions/downloads") + "." + this.viewSelector + ".html";
		return pathResolves(path) ? path : null;
	}

	public String getShareActionUrl() {
		String path = (String) this.properties.get("config/actions/share/path", this.rootPath + "/actions/share") + "."
				+ this.viewSelector + ".html";
		return pathResolves(path) ? path : null;
	}

	public String getAssetDetailsPath() {
		return (String) this.properties.get("config/asset-details/defaultPath", this.rootPath + "/details");
	}

	public String getAssetDetailsUrl() {
		return getAssetDetailsPath() + ".html";
	}

	public String getRootPath() {
		return getRootPath(this.currentPage);
	}

	private boolean compareEnablementValue(ValueMap properties, String propertyName, ActionEnablements... validValues) {
		String strValue = (String) properties.get(propertyName, ActionEnablements.NEVER.value);
		ActionEnablements enablementVal = ActionEnablements.forValue(strValue);
		for (ActionEnablements enablement : validValues) {
			if (enablement == enablementVal)
				return true;
		}
		return false;
	}

	private boolean pathResolves(String path) {
		Resource resource = this.request.getResourceResolver().resolve((HttpServletRequest) this.request, path);
		return (resource != null && !ResourceUtil.isNonExistingResource(resource));
	}

	private String getRootPath(Page currentPage) {
		ResourceResolver resourceResolver = this.request.getResourceResolver();
		Page page = currentPage;
		do {
			if (page == null)
				continue;
			for (String resourceType : rootResourceTypes) {
				if (page.getContentResource() != null
						&& resourceResolver.isResourceType(page.getContentResource(), resourceType))
					return page.getPath();
				page = page.getParent();
			}
		} while (page != null);
		if (currentPage != null) {
			logger.warn(
					"Could not find a valid Asset Share Commons root page for [ {} ]. Check to ensure a parent page sling:resourceSuperTypes one of [ {} ]",
					currentPage.getPath(), StringUtils.join((Object[]) rootResourceTypes, ","));
		} else {
			logger.warn(
					"Could not find a valid Asset Share Commons root page for because the current page could not be resolved.");
		}
		return "/";
	}

	private enum ActionEnablements {
		ALWAYS("true"), NEVER("false"), CART("cart"), COLLECTIONS("assetshare-collections");

		private String value;

		ActionEnablements(String value) {
			this.value = value;
		}

		public static ActionEnablements forValue(String value) {
			for (ActionEnablements enablement : values()) {
				if (enablement.value.equalsIgnoreCase(value))
					return enablement;
			}
			return NEVER;
		}
	}

	@Override
	public String getAssetShareCollectionsActionUrl() {
		String path = (String) this.properties.get("config/actions/assetshare-collections/path",
				this.rootPath + "/actions/assetshare-collections") + "." + this.viewSelector + ".html";
		return pathResolves(path) ? path : null;
	}

	@Override
	public String getAssetShareTermsActionUrl() {
		String path = (String) this.properties.get("config/actions/termsandconditions/path",
				this.rootPath + "/actions/termsandconditions") + "." + this.viewSelector + ".html";
		return pathResolves(path) ? path : null;
	}

	@Override
	public boolean isAssetShareCollectionsEnabled() {
		return (this.properties.get("config/actions/assetshare-collections/enabled", false)
				&& getAssetShareCollectionsActionUrl() != null);
	}

	public boolean isDownloadEnabledCollections() {
		if (isAssetShareCollectionsEnabled())
			return (compareEnablementValue(this.properties, "config/actions/download/enabled",
					new ActionEnablements[]{ActionEnablements.ALWAYS, ActionEnablements.COLLECTIONS})
					&& getDownloadActionUrl() != null);
		return false;
	}

	public boolean isShareEnabledCollections() {
		if (isAssetShareCollectionsEnabled() && this.shareService != null)
			return (compareEnablementValue(this.properties, "config/actions/share/enabled",
					new ActionEnablements[]{ActionEnablements.ALWAYS, ActionEnablements.COLLECTIONS})
					&& getShareActionUrl() != null);
		return false;
	}

}
