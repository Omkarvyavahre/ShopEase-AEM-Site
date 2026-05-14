/*
 *  Copyright 2015 Adobe Systems Incorporated
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package com.nbc.ubd.caf.core.models;

import com.day.cq.i18n.I18n;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.day.cq.wcm.api.Page;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AllowedTagCheck;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.pojos.FeaturedItem;
import com.nbc.ubd.caf.core.pojos.FeaturedTag;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.ChildResource;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.util.*;

@Model(adaptables = {Resource.class, SlingHttpServletRequest.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class FeaturedTagsModel {

	@Self
	@Required
	private SlingHttpServletRequest request;

	@SlingObject
	private SlingHttpServletResponse response;

	@Inject
	@Required
	private Page currentPage;

	@SlingObject
	private ResourceResolver resourceResolver;

	@Inject
	@Required
	private transient RunModesConfig runModesConfig;

	@Inject
	@Required
	private transient UserPreferencesService userPreferencesService;

	@Inject
	@Required
	private transient CAFPermissionsService cafPermissionsService;

	@Inject
	@Getter
	String title;

	@Inject
	@Getter
	String defaultThumbnailPath;

	@ChildResource(name = "caf-search-type")
	String cafSearchType = CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name();

	@ChildResource
    public List<FeaturedTag> featuredTags;

	@Getter
	List<FeaturedItem> featuredItems = new ArrayList<>();

	@Getter
	boolean showComponent = true;

	@Getter
	boolean usingDefaultTags = true;

	@Getter
	String noDefaultText;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@PostConstruct
    public void init() throws RepositoryException {

		long startTime = System.currentTimeMillis();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
			if (null != tagManager) {

				if (!(runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
						&& request.getRequestURI().contains("/editor.html/"))) {

					AzureUserPreferencesModel userPreferencesModel = userPreferencesService.getUserPreferences(null, resourceResolver.adaptTo(Session.class), request, response);
					if (null != userPreferencesModel) {
						Collection<AzureUserPreferenceModel> preferences = userPreferencesModel.getUserPreferences();
						String componentType = cafSearchType.equalsIgnoreCase(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name()) ?
								CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name() :
								CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE.name();

						showComponent = !userPreferencesService.GetUserPreferenceValue(componentType, preferences).equalsIgnoreCase("off");

						// set featuredTags based on user preferences
						if (showComponent) {
							String preferredTags = null;
							if (componentType.equalsIgnoreCase(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name())) {
								if (!userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP_LIST.name(), preferences).equalsIgnoreCase("off")) {
									preferredTags = userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.USER_SELECTED_FEATURED_IP.name(), preferences);
								}
							} else if (componentType.equalsIgnoreCase(CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE.name())) {
								if (!userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.SHOW_BROWSE_BY_ASSET_TYPE_LIST.name(), preferences).equalsIgnoreCase("off")) {
									preferredTags = userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.USER_SELECTED_ASSET_TYPES.name(), preferences);
								}
							}

							if (StringUtils.isNotEmpty(preferredTags)) {
								usingDefaultTags = false;
								featuredTags = new ArrayList<>();
								String[] tagPaths = preferredTags.split(",");
								for (String tagPath : tagPaths) {
									FeaturedTag featuredTag = new FeaturedTag();
									featuredTag.setTagPath(CAFUtils.getTagIdFromTagPath(tagPath, tagManager));
									featuredTags.add(featuredTag);
								}
							}
						}
					}
				}

				if (showComponent) {
					if (null != featuredTags) {

						boolean checkPermissions = false;
						SortedMap<String, SortedSet<String>> ipMap = null;

						// get IP Family and Property tags user has access to
						for (FeaturedTag featuredTag : featuredTags) {
							if (featuredTag.getTagPath().contains(CAFConstants.CAF_TAGS_ID_PREFIX + CAFConstants.IP_FAMILY_TAGNAME)
									|| featuredTag.getTagPath().contains(CAFConstants.CAF_TAGS_ID_PREFIX + CAFConstants.PROPERTY_TAGNAME)) {
								checkPermissions = true;
								break;
							}
						}

						if (checkPermissions) {
							List<String> fields = new ArrayList<>();
							Map<String, List<String>> valuesMap = new HashMap<>();
							for (FeaturedTag featuredTag : featuredTags) {
								String tagValue = featuredTag.getTagPath();
								String tagName = StringUtils.substringBefore(tagValue, "/").replaceAll("caf-tags", "caf");

								// add to fields list
								if (!fields.contains(tagName)) {
									fields.add(tagName);
								}

								// add to fields and values map
								List<String> values;
								if (!valuesMap.containsKey(tagName)) {
									values = new ArrayList<>();
								} else {
									values = valuesMap.get(tagName);
								}
								values.add(tagValue);
								valuesMap.put(tagName, values);
							}

							ipMap = cafPermissionsService.getIPFamiliesPropertiesndAssetTypesForUser(fields, valuesMap, request, response, runModesConfig);
						}

						SortedSet<String> ipFamilies = null;
						SortedSet<String> properties = null;

						for (FeaturedTag featuredTag : featuredTags) {

							boolean allowed = true;
							if (checkPermissions && null != ipMap) {

								// check ip family permissions
								if (featuredTag.getTagPath().startsWith(CAFConstants.CAF_TAGS_ID_PREFIX + CAFConstants.IP_FAMILY_TAGNAME)) {
									AllowedTagCheck allowedTagCheck = isTagAllowed(CAFConstants.IP_FAMILY_TAGNAME, ipFamilies, featuredTag, ipMap);
									ipFamilies = null == ipFamilies ? allowedTagCheck.getTagSortedSet() : ipFamilies;
									allowed = allowedTagCheck.isTagAllowed();
								}

								// check property permissions
								else if (featuredTag.getTagPath().startsWith(CAFConstants.CAF_TAGS_ID_PREFIX + CAFConstants.PROPERTY_TAGNAME)) {
									AllowedTagCheck allowedTagCheck = isTagAllowed(CAFConstants.PROPERTY_TAGNAME, properties, featuredTag, ipMap);
									properties = null == properties ? allowedTagCheck.getTagSortedSet() : properties;
									allowed = allowedTagCheck.isTagAllowed();
								}
							}

							if (allowed) {
								String tagPath = featuredTag.getTagPath(); // replace may not be needed. not harmful having here.
								if (StringUtils.isNotEmpty(tagPath)) {

									Tag tag = tagManager.resolve(tagPath);
									FeaturedItem featuredItem = new FeaturedItem();
									featuredItem.setName(tag.getName());
									featuredItem.setTitle(tag.getTitle(currentPage.getLanguage()));
									featuredItem.setPath(tagPath);
									featuredItem.setTagId(CAFUtils.getTagIdFromTagPath(tagPath, tagManager));

									// set thumbnail image source. default or value if one exists on tag
									String thumbnailSrcUrl = defaultThumbnailPath;
									Resource tagResource = serviceResourceResolver.getResource(tag.getPath());
									if (null != tagResource) {
										ValueMap valueMap = tagResource.getValueMap();
										if (valueMap.containsKey(CAFConstants.CAF_PROPERTY_TAG_THUMBNAIL_IMAGE)) {
											String thumbnailPath = valueMap.get(CAFConstants.CAF_PROPERTY_TAG_THUMBNAIL_IMAGE, String.class);
											if (StringUtils.isNotEmpty(thumbnailPath)) {
												thumbnailSrcUrl = thumbnailPath;
											}
										}
									}
									featuredItem.setThumbnailSrcUrl(thumbnailSrcUrl);

									// set href
									String pathname = request.getRequestURI();
									if (pathname.equals("/")) {
										pathname = "content/asset-share-commons/en/search.html";
									} else {
										pathname = pathname.replace(".html", "/search.html");
									}
									pathname += "?tag=" + tagPath;

									featuredItem.setHref(pathname);

									featuredItems.add(featuredItem);
								}
							}
						}
					}

					// get translation of default text in scenario where user has no access to default tags, and has not specified their own tags.
					if (null == featuredItems || featuredItems.isEmpty()) {
						Locale pageLang = currentPage.getLanguage(false);
						ResourceBundle resourceBundle = request.getResourceBundle(pageLang);
						I18n i18n = new I18n(resourceBundle);

						noDefaultText = i18n.get("Select your featured assets from the <a>My Preferences</a> page.");
					}
				}
			}
		}

		logger.debug("timer: featuredTagsModel init(): {} ms for {}", System.currentTimeMillis() - startTime, request.getResourceResolver().getUserID());
	}

	private AllowedTagCheck isTagAllowed(String tagName, SortedSet<String> tagSortedSet, FeaturedTag featuredTag, SortedMap<String, SortedSet<String>> ipMap) {
		AllowedTagCheck allowedTagCheck = new AllowedTagCheck();

		if (null != tagSortedSet || null != ipMap.get(tagName)) {

			if (null == tagSortedSet) {
				tagSortedSet = ipMap.get(tagName);
			}

			allowedTagCheck.setTagAllowed(tagSortedSet.contains(featuredTag.getTagPath()));
			allowedTagCheck.setTagSortedSet(tagSortedSet);
		}

		return allowedTagCheck;
	}
}
