package com.nbc.ubd.caf.core.services.impl;

import com.adobe.aem.commons.assetshare.search.SearchSafety;
import com.adobe.granite.crypto.CryptoException;
import com.adobe.granite.crypto.CryptoSupport;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import com.nbc.ubd.caf.core.config.CAFFeatureFlagConfig;
import com.nbc.ubd.caf.core.config.CAFSearchConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import javax.jcr.query.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component(service = CAFPermissionsService.class, immediate = true, property = {
		Constants.SERVICE_DESCRIPTION + "=CAF Permissions Service" })
public class CAFPermissionsServiceImpl implements CAFPermissionsService {

	@Reference
	private transient SearchSafety searchSafety;

	@Reference
	private transient CAFSearchConfig cafSearchConfig;

	@Reference
	private transient CAFFeatureFlagConfig cafFeatureFlagConfig;

	@Reference
	private transient CryptoSupport cryptoSupport;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	public Map<String, HashSet<String>> getAllowedPaths(SlingHttpServletRequest request, List<String> pathsToLookIn, String userId, boolean getExclusions, ResourceResolver serviceResourceResolver, boolean ignoreRSGAutomatedCUGs, boolean useMetadata) {
		Map<String, HashSet<String>> mapPaths = new ConcurrentHashMap<>();

		try {
			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			assert userManager != null;
			Authorizable authorizable = userManager.getAuthorizable(userId);

			mapPaths = getAllowedPaths(request, pathsToLookIn, authorizable, getExclusions, serviceResourceResolver, ignoreRSGAutomatedCUGs, null, null, useMetadata);
		} catch (RepositoryException e) {
			logger.error("Exception occurred querying for folders where user's CUGs are applied {}", ExceptionUtils.getStackTrace(e));
		}

		return mapPaths;
	}

	@Override
	public Map<String, HashSet<String>> getAllowedPaths(SlingHttpServletRequest request, List<String> pathsToLookIn, Authorizable userOrGroup, boolean getExclusions, ResourceResolver serviceResourceResolver, boolean ignoreRSGAutomatedCUGs, List<String> requireOneTagFields, Map<String, List<String>> tagValuesFilter, boolean useMetadata) throws RepositoryException {
		long startTime = System.currentTimeMillis();

		Map<String, HashSet<String>> mapPaths = new ConcurrentHashMap<>();

		HashSet<String> allowedPathsOrTags = new HashSet<>();
		HashSet<String> excludedPaths = new HashSet<>();

		String userId = "";

		if (null != userOrGroup) {
			userId = userOrGroup.getID();

			HashSet<String> groupIds = new HashSet<>();

			StringBuilder queryPartForGroups = new StringBuilder();

			StringBuilder logEntry = new StringBuilder();

			// add provided authorizable to query
			queryPartForGroups.append("'").append(userOrGroup.getID()).append("'");

			Map<String, String> groupsAndDisplayNames = getRecursiveGroupIdsAndDisplayNames(userOrGroup, ignoreRSGAutomatedCUGs);

			for (Map.Entry<String, String> entry : groupsAndDisplayNames.entrySet()) {

				String groupId = entry.getKey();
				String displayName = entry.getValue();

				queryPartForGroups.append(",");

				if (!StringUtils.isEmpty(logEntry)) {
					logEntry.append(", ");
				}

				queryPartForGroups.append("'").append(groupId.replaceAll("'", "''")).append("'");
				logEntry.append(displayName);

				groupIds.add(groupId);
			}

			// construct query
			String queryString = "";

			List<String> queryTagParts = getQueryTagParts(requireOneTagFields, tagValuesFilter);
			String queryTags = "";
			String queryTagsWhereClause = "";
			if (null != queryTagParts && !queryTagParts.isEmpty()) {
				queryTags = queryTagParts.get(0);
				queryTagsWhereClause = queryTagParts.get(1);
			}

			queryString = "SELECT [" + JcrConstants.JCR_PATH + queryTags + "] FROM [" + JcrConstants.NT_FOLDER + "] WHERE";
			queryString += " ISDESCENDANTNODE('" + CAFConstants.CAF_DAM_ROOT + "/en') ";

			if (useMetadata) {
				// possible future use as a performance improvement. Requires metadata-based security.
				//queryString += " AND ([" + CAFConstants.DOTSLASH + CAFConstants.DOWNLPROPERTY_PATH_FOR_METADATA_SETTING + "] in(" + queryPartForGroups + ")";
			}
			else {
				// querying cug policies
				queryString += " AND ";
				if (cafSearchConfig.isDo_empty_cug_check()) {
					queryString += "(";
				}
				queryString += "[" + CAFConstants.DOTSLASH + CAFConstants.PROPERTY_PATH_FOR_CUG_SETTING + "] in(" + queryPartForGroups + ")";
				if (cafSearchConfig.isDo_empty_cug_check()) {
					queryString += " OR LENGTH([" + CAFConstants.DOTSLASH + CAFConstants.PROPERTY_PATH_FOR_CUG_SETTING + "])<0)";
				}
			}

			if (StringUtils.isNotEmpty(queryTagsWhereClause)) {
				queryString += queryTagsWhereClause;
			}

			logger.debug("user {} found to be in these groups: {}", userId, logEntry);
			logger.debug("allowed paths query for {}: {}", userId, queryString);

			try {

				if (!this.searchSafety.isSafe(serviceResourceResolver, CAFConstants.SQL2, queryString)) {
					logger.error("query deemed unsafe and will not be executed for {}: {}", userId, queryString);
				} else {
					QueryManager queryManager = serviceResourceResolver.adaptTo(Session.class).getWorkspace().getQueryManager();
					Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
					QueryResult result = query.execute();
					if (null != result) {
						RowIterator rows = result.getRows();

						if (StringUtils.isEmpty(queryTags)) {
							// limit paths to any provided filters. Faster to iterate here than add to prior query.
							while (rows.hasNext()) {
								String pathFound = ((Row) rows.next()).getValue(JcrConstants.JCR_PATH).getString();
								if (null != pathsToLookIn && !pathsToLookIn.isEmpty()) {
									for (String pathToLookIn : pathsToLookIn) {
										if (pathFound.equals(pathToLookIn) || pathFound.startsWith(pathToLookIn)) {
											allowedPathsOrTags.add(pathFound);
											break;
										}
									}
								} else {
									allowedPathsOrTags.add(pathFound);
								}
							}
						}

						// return the tags for each folder path. Use a different map format, do not use allowed and excluded paths.
						// instead use path: [{tag: value}]
						// output is a map of path to list of tags for the path, respective of requireOneTagFields values
						else {
							if (null == tagValuesFilter || tagValuesFilter.isEmpty()) {
								// return just the
							}
							while (rows.hasNext()) {
								Row row = (Row) rows.next();

								String pathFound = row.getValue(JcrConstants.JCR_PATH).getString();
								allowedPathsOrTags = new HashSet<>();

								for (String tagField : requireOneTagFields) {
									Value tagValue = row.getValue("./" + CAFConstants.JCR_CONTENT_METADATA + "/" + tagField);
									if (null != tagValue) {
										allowedPathsOrTags.add(tagValue.getString());
									}
								}

								if (!allowedPathsOrTags.isEmpty()) {
									mapPaths.put(pathFound, allowedPathsOrTags);
								}
							}
						}
					}
				}
			} catch (RepositoryException | IllegalArgumentException e) {
                logger.error("Exception occurred querying for allowed paths for user {}", userId, e);
			}

			if (getExclusions && StringUtils.isEmpty(queryTags) ) {
				excludedPaths = getAllowedPathExclusions(userOrGroup, allowedPathsOrTags, groupIds, serviceResourceResolver);
			}
		}

		if (null == requireOneTagFields || requireOneTagFields.isEmpty()) {
			mapPaths.put(CAFConstants.ALLOWED_PATHS, CAFUtils.sortHashSet(allowedPathsOrTags));
			mapPaths.put(CAFConstants.EXCLUDED_PATHS, CAFUtils.sortHashSet(excludedPaths));

			// rollup folders to commons parents
			doRollups(request, mapPaths);
		}

		logger.debug("allowed and excluded paths for user {}: {}", userId, mapPaths);

		logger.debug("timer: getAllowedPaths: {} ms for {}", System.currentTimeMillis() - startTime, request.getResourceResolver().getUserID());

		return mapPaths;
	}

	List<String> getQueryTagParts(List<String> requireOneTagFields, Map<String, List<String>> tagValuesFilter) {
		List<String> returnValues = new ArrayList<>();

		// prepare tags for query if provided
		StringBuilder queryTags = new StringBuilder();
		StringBuilder queryTagsWhereClause = new StringBuilder();

		if (null != requireOneTagFields && !requireOneTagFields.isEmpty()) {
			for (String tagField : requireOneTagFields) {
				// example expected value: caf:ip-family
				queryTags.append("],[./" + CAFConstants.JCR_CONTENT_METADATA + "/").append(tagField);
			}

			queryTagsWhereClause.append(" AND (");

			if (null != tagValuesFilter && !tagValuesFilter.isEmpty()) {
				boolean isFirst = true;

				for (String tagField : tagValuesFilter.keySet()) {
					for (String tagValue : tagValuesFilter.get(tagField)) {
						if (!isFirst) {
							queryTagsWhereClause.append(" OR ");
						}
						else {
							isFirst = false;
						}

						queryTagsWhereClause.append("[./" + CAFConstants.JCR_CONTENT_METADATA + "/").append(tagField)
								.append("] = '").append(tagValue).append("'");
					}
				}
			}
			else {
				boolean isFirst = true;
				for (String tagField : requireOneTagFields) {
					if (!isFirst) {
						queryTagsWhereClause.append(" OR ");
					}
					else {
						isFirst = false;
					}
					queryTagsWhereClause.append("[./" + CAFConstants.JCR_CONTENT_METADATA + "/").append(tagField)
							.append("] IS NOT NULL");
				}
			}

			queryTagsWhereClause.append(")");

			returnValues.add(queryTags.toString());
			returnValues.add(queryTagsWhereClause.toString());
		}

		return returnValues;
	}

	@Override
	public HashSet<String> getAllowedPathExclusions(Authorizable userOrGroup, HashSet<String> allowedPaths, HashSet<String> groupIds, ResourceResolver serviceResourceResolver) throws RepositoryException {

		HashSet<String> excludedPaths = new HashSet<>();

		if (null != userOrGroup) {
			String userId = userOrGroup.getID();

			try {

				StringBuilder queryPart = new StringBuilder();

				// add provided authorizable to query
				queryPart.append(" AND [" + CAFConstants.DOTSLASH + CAFConstants.PROPERTY_PATH_FOR_CUG_SETTING + "] <> '" + userOrGroup.getID() + "'");

				//
				for (String allowedPath : allowedPaths) {

					for (String groupId : groupIds) {
						queryPart.append(" AND [" + CAFConstants.DOTSLASH + CAFConstants.PROPERTY_PATH_FOR_CUG_SETTING + "] <> '" + groupId + "'");
					}

					// construct query
					String queryString = "SELECT [" + JcrConstants.JCR_PATH + "] FROM [" + JcrConstants.NT_FOLDER + "] WHERE "
							+ "ISDESCENDANTNODE('" + allowedPath.replace("'", "''") + "')"
							+ "AND [" + CAFConstants.DOTSLASH + CAFConstants.PROPERTY_PATH_FOR_CUG_SETTING + "] is not null "
							+ queryPart;



					if (!this.searchSafety.isSafe(serviceResourceResolver, CAFConstants.SQL2, queryString)) {
						logger.error("query deemed unsafe and will not be executed for {}: {}", userId, queryString);

					} else {
						QueryManager queryManager = serviceResourceResolver.adaptTo(Session.class).getWorkspace().getQueryManager();
						Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
						QueryResult result = query.execute();
						RowIterator rows = result.getRows();

						while (rows.hasNext()) {
							excludedPaths.add(((Row) rows.next()).getValue(JcrConstants.JCR_PATH).getString());
						}
					}
				}

			} catch (RepositoryException e) {
				logger.error("Exception occurred querying for allowed paths for user " + userId, e);
			}
		}

		return excludedPaths;
	}

	/**
	 *
	 * @param request
	 * @param allowedAndExcludedPaths
	 * @return
	 */
	private Map<String, HashSet<String>> doRollups(SlingHttpServletRequest request, Map<String, HashSet<String>> allowedAndExcludedPaths) {

		if (cafSearchConfig.isDo_allowed_and_excluded_path_rollups()
				|| CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).equals(CAFConstants.FEATURE_FLAG.VERSION2)) { //TODO: remove version 2 flag if this works well in Prod

			// allowed paths rollup
			HashSet<String> originalAllowedPaths = allowedAndExcludedPaths.get(CAFConstants.ALLOWED_PATHS);
			if (null != originalAllowedPaths) {
				HashSet<String> consolidatedAllowedPaths = CAFUtils.rollupPathsToNewSet(originalAllowedPaths);

				if (null != consolidatedAllowedPaths) {
					if (consolidatedAllowedPaths.size() < originalAllowedPaths.size()) {
						// replace the allowed list with the new consolidated list
						allowedAndExcludedPaths.put(CAFConstants.ALLOWED_PATHS, consolidatedAllowedPaths);
					}
				}
			}

			// excluded paths rollup
			HashSet<String> originalExcludedPaths = allowedAndExcludedPaths.get(CAFConstants.EXCLUDED_PATHS);
			if (null != originalExcludedPaths) {
				HashSet<String> consolidatedExcludedPaths = CAFUtils.rollupPathsToNewSet(originalExcludedPaths);

				if (null != consolidatedExcludedPaths) {
					if (consolidatedExcludedPaths.size() < originalExcludedPaths.size()) {
						// replace the excluded list with the new consolidated list
						allowedAndExcludedPaths.put(CAFConstants.EXCLUDED_PATHS, consolidatedExcludedPaths);
					}
				}
			}
		}

		return allowedAndExcludedPaths;
	}

	/**
	 * @param userOrGroup
	 * @return
	 * @throws RepositoryException
	 */
	public Map<String, String> getRecursiveGroupIdsAndDisplayNames(Authorizable userOrGroup, boolean ignoreRSGAutomatedCUGs) throws RepositoryException {

		Map<String, String> userGroupIds = new HashMap<>();

		Iterator<Group> groups = userOrGroup.memberOf();

		while (groups.hasNext()) {

			Group group = groups.next();

			boolean skipOmitted = false;
			for (String omittedGroup : CAFUtils.groupsAlwaysOmittedFromRecursion()) {
				if (omittedGroup.equalsIgnoreCase(group.getID())) {
					skipOmitted = true;
					break;
				}
			}

			if (!skipOmitted) {
				String groupId = group.getID();

				// do not include RSG groups in logic. RSG queries constructed later via metadata
				if (ignoreRSGAutomatedCUGs && (groupId.startsWith(CAFConstants.COMPANY_CUG_NAME_PREFIX)
						|| groupId.startsWith(CAFConstants.PROPERTY_CUG_NAME_PREFIX))) {
					continue;
				}
				String groupDisplayName = groupId;

				if (logger.isDebugEnabled()) {
					Value[] groupDisplayNameValue = group.getProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME);
					if (null != groupDisplayNameValue && null != groupDisplayNameValue[0]) {
						groupDisplayName = groupDisplayNameValue[0].getString();
					}
				}

				userGroupIds.put(groupId, groupDisplayName);

			}
		}

		return userGroupIds;
	}

	/**
	 * @param path
	 * @return
	 */
	@Override
	public LinkedHashMap<String, String[]> getRsgIdsOnFolders(String path, ResourceResolver serviceResourceResolver) {

		LinkedHashMap<String, String[]> mapPaths = new LinkedHashMap<>();

		if (null != path) {

			String rsgProfileProperty = CAFConstants.DOTSLASH + CAFConstants.JCR_CONTENT_METADATA
					+ CAFConstants.BACKSLASH + CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY;

			// construct query
			String queryString = "SELECT [" + JcrConstants.JCR_PATH + "] "
					+ "FROM [" + JcrConstants.NT_FOLDER + "] WHERE "
					+ "[" + rsgProfileProperty + "] is not null "
					+ "AND ISDESCENDANTNODE('" + path.replaceAll("'", "''") + "') "
					+ "ORDER BY [" + JcrConstants.JCR_PATH + "]";

			logger.debug("query {}", queryString);

			try {

				if (!this.searchSafety.isSafe(serviceResourceResolver, CAFConstants.SQL2, queryString)) {
					logger.error("query deemed unsafe and will not be executed: {}", queryString);
				} else {
					QueryManager queryManager = serviceResourceResolver.adaptTo(Session.class).getWorkspace().getQueryManager();
					Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
					QueryResult result = query.execute();
					RowIterator rows = result.getRows();

					while (rows.hasNext()) {
						Row row = (Row) rows.next();
						String _path = row.getValue(JcrConstants.JCR_PATH).getString();
						Resource resource = serviceResourceResolver.getResource(_path + CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA);
						String[] _rsgIds = resource.getValueMap().get(CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY, String[].class);

						mapPaths.put(_path, _rsgIds);
					}
				}
			} catch (RepositoryException e) {
				logger.error("Exception occurred querying for folders where user's CUGs are applied {}", ExceptionUtils.getStackTrace(e));
			}

		}

		return mapPaths;
	}

	@Override
	public JsonObject getAppliedGroupsOnFolder(String path, ResourceResolver serviceResourceResolver) throws RepositoryException {

		JsonObject returnObject = new JsonObject();
		JsonArray array = new JsonArray();

		String queryString = "SELECT [" + JcrConstants.JCR_PATH + "] FROM [rep:CugPolicy] "
				+ "WHERE ISDESCENDANTNODE('" + path.replaceAll("'", "''") + "') ";

		RowIterator rows = null;

		try {
			Session session = serviceResourceResolver.adaptTo(Session.class);
			assert session != null;

			QueryManager queryManager = session.getWorkspace().getQueryManager();
			Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
			QueryResult result = query.execute();
			rows = result.getRows();

			if (!rows.hasNext()) {
				// no cug policies
			}
			else {
				while (rows.hasNext()) {

					UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
					if (null != userManager) {

						Row row = (Row) rows.next();
						String _path = row.getPath();

						Node node = session.getNode(_path);
						if (node.hasProperty(CAFConstants.PROPERTY_CUG_SETTING)) {
							Property property = node.getProperty(CAFConstants.PROPERTY_CUG_SETTING);
							Value[] values = property.getValues();
							if (null != values && values.length > 0) {
								for (Value value : values) {
									if (null != value) {
										String _value = value.getString();
										if (!StringUtils.isEmpty(_value)) {

											Authorizable auth = userManager.getAuthorizable(_value);
											if (null != auth) {

												String _pathForJson = _path.replace(CAFConstants.BACKSLASH + CAFConstants.REP_CUG_POLICY, "");

												JsonObject cugEntry = new JsonObject();
												cugEntry.addProperty("path", _pathForJson);
												cugEntry.addProperty("type", "direct");

												String name = auth.getID();
												if (auth.hasProperty(CAFConstants.PROFILE_FIRSTNAME)) {
													Value[] authProperty = auth.getProperty(CAFConstants.PROFILE_FIRSTNAME);
													name = authProperty[0].getString();
												}
												cugEntry.addProperty("cug", name);
												array.add(cugEntry);

												if (auth.isGroup()) {
													Group group = (Group) auth;
													Iterator<Authorizable> members = group.getMembers();
													while (members.hasNext()) {
														Authorizable nestedAuth = members.next();
														if (null != nestedAuth && nestedAuth.isGroup()) {
															cugEntry = new JsonObject();
															cugEntry.addProperty("path", _pathForJson);
															cugEntry.addProperty("type", "indirect");
															String nestedName = nestedAuth.getID();
															if (nestedAuth.hasProperty(CAFConstants.PROFILE_FIRSTNAME)) {
																Value[] nestedAuthProperty = nestedAuth.getProperty(CAFConstants.PROFILE_FIRSTNAME);
																nestedName = nestedAuthProperty[0].getString();
															}
															cugEntry.addProperty("cug", nestedName);
															array.add(cugEntry);
														}
													}
												}
											}
										}
									}
								}
							}
						}
					}
				}
			}

			returnObject.add("cugs", array);

		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		return returnObject;
	}

	@Override
	public HashSet<String> getRSGPropertyIdsUserHasAccessTo(Authorizable currentUser) throws RepositoryException {

		HashSet<String> allowedRSGPropertyIds = new HashSet<>();

		long startTime = System.currentTimeMillis();

		Iterator<Group> userGroups = currentUser.memberOf();

		while (userGroups.hasNext()) {

			Group userGroup = userGroups.next();

			String groupName = userGroup.getID();

			if (groupName.startsWith(CAFConstants.PROPERTY_CUG_NAME_PREFIX)) {
				// get the property id from the property CUG's internal name suffix

				String rsgId = StringUtils.substringAfterLast(groupName, CAFConstants.UNDERSCORE);

				if (!StringUtils.isEmpty(rsgId)
						&& !allowedRSGPropertyIds.contains(rsgId)) {
					allowedRSGPropertyIds.add(rsgId);
				}
			}
		}

		long runTime = System.currentTimeMillis() - startTime;
		logger.debug("time to get the folder paths a user belongs to based on group membership and group metadata via access control APIs: {} ms", runTime);

		return allowedRSGPropertyIds;
	}

	@Override
	public SortedMap<String, SortedSet<String>> getIPFamiliesPropertiesndAssetTypesForUser(List<String> requireOneTagFields, Map<String, List<String>> tagValuesFilter, final SlingHttpServletRequest request, SlingHttpServletResponse response, RunModesConfig runModesConfig) throws RepositoryException {

		SortedMap<String, SortedSet<String>> ipMap;

		ResourceResolver userResourceResolver = request.getResourceResolver();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			// attempt to get the map from the encrypted cookie
			 ipMap = getSortedStringSortedSetMapFromCookie(request, response, cryptoSupport);

			if (null == ipMap || ipMap.isEmpty()) {
				ipMap = new TreeMap<>();

				Session session = serviceResourceResolver.adaptTo(Session.class);
				if (null != session) {
					UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);
					if (null != serviceUserManager) {
						Authorizable currentUser = serviceUserManager.getAuthorizable(Objects.requireNonNull(userResourceResolver.getUserID()));

						if (null != currentUser) {
							TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
							if (null != tagManager) {

								// get all asset types
								Tag assetTypeRoot = tagManager.resolve(CAFConstants.CAF_TAGS_ROOT + CAFConstants.BACKSLASH + CAFConstants.ASSET_TYPE_TAGNAME);
								ipMap.put(CAFConstants.ASSET_TYPE_TAGNAME, addToIPMap(assetTypeRoot));

								// 1: SSO and author instance users
								// need an administrative resolver to iterate user's groups
								Group ssoDefaultGroup = (Group) serviceUserManager.getAuthorizable(CAFConstants.CAF_DEFAULT_SSO_GROUP_ID);
								String userPath = currentUser.getPath();
								if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
										/*|| userPath.contains(CAFConstants.SSO_USERS_INTERMEDIATE_PATH)
										|| (null != ssoDefaultGroup
										&& CAFUtils.UserAndGroupUtils.recursiveIsMember(ssoDefaultGroup, currentUser))  //ssoDefaultGroup.isMember(currentUser))*/
								) {

									// get all ip families
									Tag ipFamilyRoot = tagManager.resolve(CAFConstants.CAF_TAGS_ROOT + CAFConstants.BACKSLASH + CAFConstants.IP_FAMILY_TAGNAME);
									ipMap.put(CAFConstants.IP_FAMILY_TAGNAME, addToIPMap(ipFamilyRoot));

									// get all properties
									Tag propertyRoot = tagManager.resolve(CAFConstants.CAF_TAGS_ROOT + CAFConstants.BACKSLASH + CAFConstants.PROPERTY_TAGNAME);
									ipMap.put(CAFConstants.PROPERTY_TAGNAME, addToIPMap(propertyRoot));

								} else {

									// return a map of paths the user has access to, that have at least one of the requireOneTagFields tags applied to it
									Map<String, HashSet<String>> mapPaths = getAllowedPaths(request, null, currentUser, false, serviceResourceResolver, false, requireOneTagFields, tagValuesFilter, false);

									long startTime = System.currentTimeMillis();

									// re-structure as a map of the tag its matched tag values. Get the titles once distinct.
									SortedSet<String> allTagValuesAndTitlesMap = collateUniqueTags(mapPaths);

									// Iterate through the original set
									for (String entry : allTagValuesAndTitlesMap) {
										// Extract the part before the first "/" and remove the "caf-tags:" prefix
										String prefix = entry.split("/")[0].replace(CAFConstants.CAF_TAGS_ID_PREFIX, "");

										// Add the entry to the correct set in the transformed map
										ipMap.computeIfAbsent(prefix, k -> new TreeSet<>()).add(entry);
									}

									logger.debug("timer: addToIpMapForExternal loops: {} ms for {}", System.currentTimeMillis() - startTime, currentUser.getID());

								}
							}
						}
					}
				}

				// ******
				// ******
				// commenting because object size is too large for a cookie
				// save to cookie, encrypted
				/*try {
					CAFUtils.CookieUtils.CreateCookie(CAFConstants.USER_COMPONENT_IPFAMILIES_PROPERTIES_ASSETTYPES_MAP, cryptoSupport.protect(new Gson().toJson(ipMap, SortedMap.class)), response);
				} catch (CryptoException | JsonSyntaxException e) {
					logger.error("error saving user allowed ip cookie", e);
				}*/
			}

		} catch (RepositoryException e) {
			logger.error("error getting ip familes andor properties for user", e);
			throw e;
		}

		return ipMap;
	}

	private SortedMap<String, SortedSet<String>> getSortedStringSortedSetMapFromCookie(SlingHttpServletRequest request, SlingHttpServletResponse response, CryptoSupport cryptoSupport) {
		SortedMap<String, SortedSet<String>> ipMap = null;

		// use encrypted cookie value if exists
		String cookieVal;

		try {
			cookieVal = CAFUtils.CookieUtils.GetDecryptedCookieValue(CAFConstants.USER_COMPONENT_IPFAMILIES_PROPERTIES_ASSETTYPES_MAP, request, cryptoSupport);

			if (StringUtils.isNotEmpty(cookieVal)) {

				TypeToken<SortedMap<String, SortedSet<String>>> token = new TypeToken<SortedMap<String, SortedSet<String>>>() {};
				ipMap = new Gson().fromJson(cookieVal, token.getType());
			}
		} catch (CryptoException | JsonSyntaxException e) {
			logger.warn("error getting cookie value for user preferences. Deleting cookie. Message: {}", e.getMessage());
			CAFUtils.CookieUtils.DeleteCookie(CAFConstants.USER_COMPONENT_IPFAMILIES_PROPERTIES_ASSETTYPES_MAP, request, response);
		}

		return ipMap;
	}

	private SortedSet<String> collateUniqueTags(Map<String, HashSet<String>> mapPaths) {
		SortedSet<String> allUniqueTagValues = new TreeSet<>();

		// add all unique tags across all retrieved paths, to a new map. Get titles.
		for (String allowedPath : mapPaths.keySet()) {
			HashSet<String> tagValues = mapPaths.get(allowedPath);
			if (null != tagValues && !tagValues.isEmpty()) {
				for (String tagValue : tagValues) {
					if (StringUtils.isNotEmpty(tagValue)) {
                        allUniqueTagValues.add(tagValue);
					}
				}
			}
		}

		return allUniqueTagValues;
	}

	private String getTagTitle(TagManager tagManager, String tagId, Locale locale) {
		Tag tag = tagManager.resolve(tagId);
		if (null != tag) {
			if (null == locale) {
				return tag.getTitle();
			} else {
				return tag.getTitle(locale);
			}
		}

		return tagId;
	}

	private void addToIpMapForExternal(SortedMap<String, String> treeMap, String tagProperty, String path, Locale locale, TagManager tagManager, ResourceResolver userResourceResolver, boolean recurseUp, boolean recurseDown) {
		if (StringUtils.isNotEmpty(path)) {

			Resource mdResource = userResourceResolver.getResource(path
					+ CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA);

			if (null != mdResource) {

				ValueMap properties = mdResource.getValueMap();

				String[] _ipTags = null;

				if (properties.containsKey(tagProperty)) {
					_ipTags = properties.get(tagProperty, String[].class);
				}

				if (null != _ipTags) {
					for (String _tag : _ipTags) {
						if (!treeMap.containsKey(_tag)) {
							String _tagTitle = getTagTitle(tagManager, _tag, locale);
							treeMap.put(_tag, _tagTitle);
						}
					}
				}

				if (recurseUp) {
					if (!path.equals(CAFConstants.CAF_DAM_ROOT + CAFConstants.BACKSLASH + CAFConstants.CAF_Languages.EN.name().toLowerCase())) {
						addToIpMapForExternal(treeMap, tagProperty,
								StringUtils.substringBeforeLast(path, CAFConstants.BACKSLASH),
								locale, tagManager, userResourceResolver, true, false);
					}
				}

				if (recurseDown) {
					Resource resource = userResourceResolver.getResource(path);
					if (null != resource) {
						if (resource.hasChildren()) {
							Iterable<Resource> children = resource.getChildren();
							for (Resource child : children) {
								if (child.getResourceType().toLowerCase().contains("folder")) {
									addToIpMapForExternal(treeMap, tagProperty,
											child.getPath(),
											locale, tagManager, userResourceResolver, false, true);
								}
							}
						}
					}
				}
			}
		}
	}

	private SortedSet<String> addToIPMap(Tag rootTag) {
		SortedSet<String> tagsSortedSet = new TreeSet<>();

		if (null != rootTag) {
			Iterator<Tag> tags = rootTag.listChildren();
			while (tags.hasNext()) {
				Tag tag = tags.next();

				tagsSortedSet.add(tag.getTagID());

				if (null != tag.listChildren()) {
					SortedSet<String> childHashSet = addToIPMap(tag);
					if (!childHashSet.isEmpty()) {
						tagsSortedSet.addAll(childHashSet);
					}
				}
			}
		}

		return tagsSortedSet;
	}
	/**
	 * deprecated by WB in lieu of getting based on querying rep nodes for cugs application
	 * throughout the repository
	 *
	 * @param currentUser
	 * @return a list of strings
	 * @throws RepositoryException
	 */
	@Deprecated
	private List<String> getRSGFolderPathsUserHasAccessToViaRSGIds(Authorizable currentUser) throws RepositoryException {

		List<String> allowedPaths = new ArrayList<>();
		List<String> propertyGroupNames = new ArrayList<>();

		long startTime = System.currentTimeMillis();

		Iterator<Group> userGroups = currentUser.memberOf();

		while (userGroups.hasNext()) {

			Group userGroup = userGroups.next();

			if (userGroup.getPrincipal().getName().startsWith(CAFConstants.COMPANY_CUG_NAME_PREFIX)) {

				// find out which property groups this company CUG is a member of. Do not recurse.
				Iterator<Group> companyCUGGroups = userGroup.memberOf();
				while (companyCUGGroups.hasNext()) {
					Group companyParentGroup = companyCUGGroups.next();
					String parentGroupName = companyParentGroup.getPrincipal().getName();
					Value[] valueParentGroupDisplayName = companyParentGroup.getProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME);
					String parentGroupDisplayName = "null";
					if (null != valueParentGroupDisplayName) {
						try {
							parentGroupDisplayName = valueParentGroupDisplayName[0].getString();
						} catch (RepositoryException e) {
							logger.warn("cannot get property display name for property group {}", parentGroupName);
						}
					}
					if (!propertyGroupNames.contains(parentGroupName) && parentGroupName.startsWith(CAFConstants.PROPERTY_CUG_NAME_PREFIX)) {

						// get the folder path from the CUG property
						Value[] valueFolderPath = companyParentGroup.getProperty(CAFConstants.DOTSLASH
								+ CAFConstants.PROFILE
								+ CAFConstants.BACKSLASH
								+ CAFConstants.RSG_AEM_GROUP_FOLDER_PATH_PROPERTY);

						boolean exists = false;
						if (null != valueFolderPath) {
							String folderPath = valueFolderPath[0].getString();
							if (!StringUtils.isEmpty(folderPath)
									&& folderPath.startsWith(CAFConstants.CAF_DAM_ROOT + "/en")
									&& !allowedPaths.contains(folderPath)) {
								allowedPaths.add(folderPath);
								exists = true;
							}
						}

						if (!exists) {
							logger.error("property group {} with display name {} does not have a folder path applied. "
											+ "External user asset search results will not include its property's assets.",
									parentGroupName, parentGroupDisplayName);
						}

						propertyGroupNames.add(parentGroupName);
					}
				}
			}
		}

		long runTime = System.currentTimeMillis() - startTime;
		logger.debug("time to get the folder paths a user belongs to based on group membership and group metadata via access control APIs: {} ms", runTime);

		return allowedPaths;
	}

}
