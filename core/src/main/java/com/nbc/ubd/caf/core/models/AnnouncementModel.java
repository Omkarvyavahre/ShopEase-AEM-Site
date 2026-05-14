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

import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.wcm.api.Page;
import com.day.cq.wcm.api.PageManager;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.query.*;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.UUID;

@Model(adaptables = {Resource.class, SlingHttpServletRequest.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class AnnouncementModel {

	@SlingObject
	private ResourceResolver resourceResolver;

	@Self
	@Required
	private SlingHttpServletRequest request;

	@SlingObject
	private SlingHttpServletResponse response;

	@Inject
	@Getter
	String displaymode;

	@Inject
	@Getter
	String numannouncements;

	@Getter
	String className;

	StringBuilder htmlBody;

	@Getter
	LinkedHashMap<String, String> annoucementMap = new LinkedHashMap<>();

	@Getter
	LinkedHashMap<String, String> panelIdsMap = new LinkedHashMap<>();

	@Inject
	@Required
	private transient RunModesConfig runModesConfig;

	@Inject
	@Required
	private transient UserPreferencesService userPreferencesService;

	@Getter
	boolean showComponent = true;

	@Getter
	String id = "accordion" + "-" + UUID.randomUUID().toString().replaceAll("-", "");

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@PostConstruct
	protected void init() throws RepositoryException {

		final String RIGHTRAIL = "rightrail";
		if (null == displaymode || displaymode.equalsIgnoreCase("fullpage")) {
			className = "fullpage";
		} else {
			className = RIGHTRAIL;
		}

		if (className.equals(RIGHTRAIL)
				&& !(runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
				&& request.getRequestURI().contains("/editor.html/"))) {

			AzureUserPreferencesModel userPreferencesModel = userPreferencesService.getUserPreferences(null, resourceResolver.adaptTo(Session.class), request, response);
			if (null != userPreferencesModel) {
				Collection<AzureUserPreferenceModel> preferences = userPreferencesModel.getUserPreferences();
				showComponent = !userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.SHOW_ANNOUNCEMENTS.name(), preferences).equalsIgnoreCase("off");
			}
		}

		if (showComponent) {

			String announcementPagePath = "/content/asset-share-commons/en/announcements";
			Resource res = resourceResolver.getResource(announcementPagePath);
			if (null != res) {

				Session session = resourceResolver.adaptTo(Session.class);
				if (null != session) {

					String queryString = "SELECT [" + JcrConstants.JCR_PATH + "] FROM [cq:Page]";
					queryString += " WHERE ISDESCENDANTNODE('" + CAFConstants.ANNOUNCEMENTS_PATH.replaceAll("'", "''") + "')";

					queryString += " order by [jcr:created] desc";

					try {
						QueryManager queryManager = session.getWorkspace().getQueryManager();
						Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
						if (CAFUtils.isNumeric(numannouncements)) {
							query.setLimit(Long.parseLong(numannouncements));
						}
						QueryResult result = query.execute();
						RowIterator rows = result.getRows();

						while (rows.hasNext()) {
							Resource resource = resourceResolver.getResource(((Row) rows.next()).getValue(JcrConstants.JCR_PATH).getString());
							if (null != resource) {
								PageManager pageManager = resourceResolver.adaptTo(PageManager.class);
								if (pageManager != null) {
									Page page = pageManager.getContainingPage(resource);
									if (page != null) {
										try {
											Node jcrContentNode = session.getNode(page.getPath() + "/jcr:content");
											NodeIterator iterator;
											String pathToCheck = jcrContentNode.getPath() + "/" + "root/responsivegrid";
											if (session.nodeExists(pathToCheck)) {
												iterator = jcrContentNode.getNode("root/responsivegrid").getNodes();
												if (null != iterator && iterator.getSize() > 0) {

													String title = "";
													htmlBody = new StringBuilder();

													while (iterator.hasNext()) {

														Node node = iterator.nextNode();
														String type = node.getProperty(JcrResourceConstants.SLING_RESOURCE_TYPE_PROPERTY).getString();
														title = jcrContentNode.getProperty(JcrConstants.JCR_TITLE).getString();

														switch (type) {
															case "core/wcm/components/title/v2/title":
															case "core/wcm/components/title/v3/title":
																if (node.hasProperty(JcrConstants.JCR_TITLE)) {
																	title = node.getProperty(JcrConstants.JCR_TITLE).getString();
																}

																break;
															case "core/wcm/components/image/v2/image":
															case "core/wcm/components/image/v3/image":
																if (node.hasProperty("fileReference")) {
																	String assetPath = node.getProperty("fileReference").getString();
																	htmlBody.append("<img src=\"");
																	htmlBody.append(assetPath);
																	htmlBody.append("\"/>");
																}

																break;
															case "core/wcm/components/text/v2/text":
															case "core/wcm/components/text/v3/text":
																if (node.hasProperty("text")) {
																	String text = node.getProperty("text").getString();
																	htmlBody.append(text);
																}
																break;

															default:
																break;
														}
													}

													annoucementMap.put(title, htmlBody.toString());
													panelIdsMap.put(title, id + "-item-" + UUID.randomUUID().toString().replaceAll("-", ""));
												}
											}

										} catch (RepositoryException e) {
											logger.error("error in model", e);
										}
									}
								}
							}
						}
					} catch (RepositoryException e) {
						logger.error("Exception occurred ReqParam {}", ExceptionUtils.getStackTrace(e));
					}
				}
			}
		}
	}
}
