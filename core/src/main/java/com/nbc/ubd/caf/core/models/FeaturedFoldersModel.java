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

import com.adobe.xfa.ut.StringUtils;
import com.day.cq.commons.jcr.JcrConstants;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.pojos.FeaturedFolder;
import com.nbc.ubd.caf.core.pojos.FeaturedItem;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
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
import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Model(adaptables = Resource.class, defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class FeaturedFoldersModel {

	@ChildResource(name = "featuredfolders")
	List<FeaturedFolder> featuredFolders;

	@Getter
	List<FeaturedItem> featuredItems = new ArrayList<>();

	@Self
	@Required
	private SlingHttpServletRequest request;

	@SlingObject
	private SlingHttpServletResponse response;

	@SlingObject
	private ResourceResolver resourceResolver;

	@Inject
	@Required
	private transient RunModesConfig runModesConfig;

	@Inject
	@Required
	private transient UserPreferencesService userPreferencesService;

	@Getter
	boolean showComponent = true;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@PostConstruct
	protected void init() throws RepositoryException {

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			Session session = serviceResourceResolver.adaptTo(Session.class);

			if (null != session) {

				if (!(runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
						&& request.getRequestURI().contains("/editor.html/"))) {
					AzureUserPreferencesModel userPreferencesModel = userPreferencesService.getUserPreferences(null, resourceResolver.adaptTo(Session.class), request, response);
					if (null != userPreferencesModel) {
						Collection<AzureUserPreferenceModel> preferences = userPreferencesModel.getUserPreferences();
						showComponent = !userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.SHOW_FEATURED_IP.name(), preferences).equalsIgnoreCase("off");
					}
				}

				if (showComponent && null != featuredFolders) {
					for (FeaturedFolder featuredFolder : featuredFolders) {

						String path = featuredFolder.getFolderpath();

						if (!session.hasPermission(path, Session.ACTION_READ)) {
							continue;
						}

						FeaturedItem featuredItem = new FeaturedItem();
						featuredItem.setPath(path);
						String name = "";
						String title = "";

						Resource folderResource = serviceResourceResolver.getResource(path);
						if (null != folderResource) {
							name = folderResource.getName();
							title = name;
							featuredItem.setThumbnailSrcUrl(CAFUtils.getFolderThumbnailUrl(folderResource));

							Node folderNode = folderResource.adaptTo(Node.class);
							if (null != folderNode) {
								String titlePropertyName = JcrConstants.JCR_CONTENT + CAFConstants.BACKSLASH + JcrConstants.JCR_TITLE;
								if (folderNode.hasProperty(titlePropertyName)) {
									String _title = folderNode.getProperty(titlePropertyName).getString();
									if (!StringUtils.isEmpty(_title)) {
										title = _title;
									}
								}
							}
						}

						featuredItem.setName(name);
						featuredItem.setTitle(title);

						featuredItems.add(featuredItem);
					}
				}
			}
		} catch (RepositoryException e) {
			logger.error("Exception occurred ReqParam {}", ExceptionUtils.getStackTrace(e));
		}
	}

	public List<FeaturedItem> getFeaturedItems() {
		return featuredItems;
	}

}
