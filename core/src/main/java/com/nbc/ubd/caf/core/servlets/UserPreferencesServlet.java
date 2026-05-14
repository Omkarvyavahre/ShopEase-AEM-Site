package com.nbc.ubd.caf.core.servlets;

import com.adobe.granite.crypto.CryptoSupport;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC User Preferences from Azure Servlet",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/user-preferences", methods = { HttpConstants.METHOD_GET, HttpConstants.METHOD_POST })
public class UserPreferencesServlet extends SlingAllMethodsServlet {

	@Reference
	private transient UserPreferencesService userPreferencesService;

	@Reference
	private transient CryptoSupport cryptoSupport;

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient CAFPermissionsService cafPermissionsService;

	private static final long serialVersionUID = 1L;

	private static final String MODEL_PROP = "preferences-model";
	private static final String IP_FAMILIES_PROP = "all-ip-families";
	private static final String PROPERTIES_PROP = "all-properties";
	private static final String ASSET_TYPES_PROP = "all-asset-types";

	private static final String PREFERENCES_COUNT = "preferences-count";

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doGet(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {
		logger.trace("Inside doGet() of UserPreferencesServlet");

		JsonObject userPreferencesResponse = new JsonObject();

		AzureUserPreferencesModel preferencesModel = userPreferencesService.getUserPreferences(null, req.getResourceResolver().adaptTo(Session.class), req, resp);
		Gson gson = new Gson();

		if (null != preferencesModel && null != preferencesModel.getUserPreferences()) {
			JsonElement jModel = gson.toJsonTree(preferencesModel, AzureUserPreferencesModel.class);
			userPreferencesResponse.add(MODEL_PROP, jModel);
			userPreferencesResponse.addProperty(PREFERENCES_COUNT, preferencesModel.getUserPreferences().size());
		} else {
			userPreferencesResponse.add(MODEL_PROP, null);
			userPreferencesResponse.addProperty(PREFERENCES_COUNT, 0);
		}

		// get ip families and properties that the user has access to
		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
			Locale locale = req.getLocale();

			// get all IP Families and Properties user has access to, and get all asset types regardless of access
			List<String> fields = new ArrayList<>();
			fields.add("caf:ip-family");
			fields.add("caf:property");
			SortedMap<String, SortedSet<String>> ipMap = cafPermissionsService.getIPFamiliesPropertiesndAssetTypesForUser(fields, null, req, resp, runModesConfig);

			// organize IP Families and get titles
			if (null != ipMap.get(CAFConstants.IP_FAMILY_TAGNAME)) {
				JsonArray ipFamiliesArray = getTagsJson(CAFConstants.IP_FAMILY_TAGNAME, "IP Families", ipMap, tagManager, locale);
				userPreferencesResponse.add(IP_FAMILIES_PROP, ipFamiliesArray);
			}

			// organize properties
			if (null != ipMap.get(CAFConstants.PROPERTY_TAGNAME)) {
				JsonArray ipFamiliesArray = getTagsJson(CAFConstants.PROPERTY_TAGNAME, "Properties", ipMap, tagManager, locale);
				userPreferencesResponse.add(PROPERTIES_PROP, ipFamiliesArray);
			}

			// organize asset types
			if (null != ipMap.get(CAFConstants.ASSET_TYPE_TAGNAME)) {
				JsonArray ipFamiliesArray = getTagsJson(CAFConstants.ASSET_TYPE_TAGNAME, "Asset Types", ipMap, tagManager, locale);
				userPreferencesResponse.add(ASSET_TYPES_PROP, ipFamiliesArray);
			}

		} catch (RepositoryException e) {
			logger.error("error getting ip families and/or properties for user", e);
		}

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.setStatus(SlingHttpServletResponse.SC_OK);

		resp.getWriter().write(userPreferencesResponse.toString());
	}

	private JsonArray getTagsJson(String tagName, String label, SortedMap<String, SortedSet<String>> ipMap, TagManager tagManager, Locale locale) {
		JsonArray tagsArray = new JsonArray();

		SortedSet<String> tagIds = ipMap.get(tagName);

		for (String tagId : tagIds) {

			// get tag title
			Tag tag = tagManager.resolve(tagId);
			if (null != tag) {
				String title = "";
				if (null == locale) {
					title = tag.getTitle();
				}
				else {
					title = tag.getTitle(locale);
				}

				JsonObject obj = new JsonObject();
				obj.addProperty("label", CAFUtils.WordUtils.toTitleCase(title));
				obj.addProperty("value", tagId);
				obj.addProperty("category", label);

				tagsArray.add(obj);
			}
		}

		return tagsArray;
	}

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {

		logger.trace("Inside doPost() of UserPreferencesServlet");

		final Session session = req.getResourceResolver().adaptTo(Session.class);

		boolean setNullValues = true;

		String showFeaturedIP = req.getParameter(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name().toLowerCase().replace("_", "-"));
		String showFeaturedIPList = req.getParameter(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP_LIST.name().toLowerCase().replace("_", "-"));
		String showBrowseByAssetType = req.getParameter(CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE.name().toLowerCase().replace("_", "-"));
		String showBrowseByAssetTypeList = req.getParameter(CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE_LIST.name().toLowerCase().replace("_", "-"));
		String showFullPropertyList = req.getParameter(CAFConstants.USER_PREFERENCES.SHOW_FULL_IP_LIST.name().toLowerCase().replace("_", "-"));
		String showAnnouncements = req.getParameter(CAFConstants.USER_PREFERENCES.SHOW_ANNOUNCEMENTS.name().toLowerCase().replace("_", "-"));
		String themeSelection = req.getParameter(CAFConstants.USER_PREFERENCES.THEME_SELECTION.name().toLowerCase().replace("_", "-"));

		String strSetNullValues = req.getParameter(CAFConstants.USER_PREFERENCES_SET_NULL_VALUES);
		if (StringUtils.isNotEmpty(strSetNullValues)) {
			setNullValues = Boolean.parseBoolean(strSetNullValues);
		}

		String[] featuredIPTags = req.getParameterValues(CAFConstants.USER_PREFERENCES.USER_SELECTED_FEATURED_IP.name().toLowerCase().replace("_", "-"));
		String[] assetTypeTags = req.getParameterValues(CAFConstants.USER_PREFERENCES.USER_SELECTED_ASSET_TYPES.name().toLowerCase().replace("_", "-"));
		String[] searchResultsIPTags = req.getParameterValues(CAFConstants.USER_PREFERENCES.USER_SELECTED_IP.name().toLowerCase().replace("_", "-"));

		JsonObject userPreferencesJSONResp = new JsonObject();

		String id = CAFUtils.getUserIdAsEmailOrIdFromProfile(session);

		AzureUserPreferencesModel model = new AzureUserPreferencesModel();

		// set host
		model.setHost(req.getServerName());

		// set user
		AzureUserModel user = new AzureUserModel();
		user.setEmail(id);
		model.setUser(user);

		List<AzureUserPreferenceModel> preferences = new ArrayList<>();
		AzureUserPreferenceModel preference = new AzureUserPreferenceModel();

		// showFeaturedIP
		if (StringUtils.isNotEmpty(showFeaturedIP) || setNullValues) {
			preference.setName(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name());
			preference.setValue(showFeaturedIP);
			preferences.add(preference);
		}

		// showFeaturedIPList
		if (StringUtils.isNotEmpty(showFeaturedIPList)) {
			preference = new AzureUserPreferenceModel();
			preference.setName(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP_LIST.name());
			preference.setValue(showFeaturedIPList);
			preferences.add(preference);
		}

		// showBrowseByAssetType
		if (StringUtils.isNotEmpty(showBrowseByAssetType)) {
			preference = new AzureUserPreferenceModel();
			preference.setName(CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE.name());
			preference.setValue(showBrowseByAssetType);
			preferences.add(preference);
		}

		// showBrowseByAssetTypeList
		if (StringUtils.isNotEmpty(showBrowseByAssetTypeList)) {
			preference = new AzureUserPreferenceModel();
			preference.setName(CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE_LIST.name());
			preference.setValue(showBrowseByAssetTypeList);
			preferences.add(preference);
		}

		// showFullPropertyList
		if (StringUtils.isNotEmpty(showFullPropertyList)) {
			preference = new AzureUserPreferenceModel();
			preference.setName(CAFConstants.USER_PREFERENCES.SHOW_FULL_IP_LIST.name());
			preference.setValue(showFullPropertyList);
			preferences.add(preference);
		}

		// showAnnouncements
		if (StringUtils.isNotEmpty(showAnnouncements)) {
			preference = new AzureUserPreferenceModel();
			preference.setName(CAFConstants.USER_PREFERENCES.SHOW_ANNOUNCEMENTS.name());
			preference.setValue(showAnnouncements);
			preferences.add(preference);
		}

		// themeSelection
		if (StringUtils.isNotEmpty(themeSelection)) {
			preference = new AzureUserPreferenceModel();
			preference.setName(CAFConstants.USER_PREFERENCES.THEME_SELECTION.name());
			preference.setValue(themeSelection);
			preferences.add(preference);
		}

		// featured IP
		if (null != featuredIPTags || setNullValues) {
			setTags(featuredIPTags, CAFConstants.USER_PREFERENCES.USER_SELECTED_FEATURED_IP.name(), preferences);
		}

		// asset types
		if (null != assetTypeTags || setNullValues) {
			setTags(assetTypeTags, CAFConstants.USER_PREFERENCES.USER_SELECTED_ASSET_TYPES.name(), preferences);
		}

		// search results IP tags
		if (null != searchResultsIPTags || setNullValues) {
			setTags(searchResultsIPTags, CAFConstants.USER_PREFERENCES.USER_SELECTED_IP.name(), preferences);
		}

		if (!preferences.isEmpty()) {

			// apply preferences to model
			model.setUserPreferences(preferences);

			// commit preferences to Azure
			model = userPreferencesService.upsertUserPreferences(model, resp);

			JsonElement jModel = new Gson().toJsonTree(model, AzureUserPreferencesModel.class);
			userPreferencesJSONResp.add(MODEL_PROP, jModel);
		}

		logger.trace("End of doPost() UserPreferencesServlet servlet {}", userPreferencesJSONResp);

		resp.getWriter().write(userPreferencesJSONResp.toString());
	}

	private List<AzureUserPreferenceModel> setTags(String[] inputData, String name, List<AzureUserPreferenceModel> preferences) {
		AzureUserPreferenceModel preference = new AzureUserPreferenceModel();
		preference.setName(name);
		if (null == inputData || inputData.length == 0) {
			preference.setValue("");
		}
		else {
			String commaDelimitedTags = "";
			for (String inputValue : inputData) {
				if (StringUtils.isNotEmpty(commaDelimitedTags)) {
					commaDelimitedTags += ",";
				}
				commaDelimitedTags += inputValue;
			}
			preference.setValue(commaDelimitedTags);
		}
		preferences.add(preference);

		return preferences;
	}

}