package com.nbc.ubd.caf.core.services;

import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;

import javax.jcr.RepositoryException;
import java.util.*;

public interface CAFPermissionsService {

	/**
	 *
	 * @param userName
	 * @param getExclusions
	 * @return
	 * @throws RepositoryException
	 */
	Map<String, HashSet<String>> getAllowedPaths(SlingHttpServletRequest request,  List<String> pathsToLookIn, String userName, boolean getExclusions, ResourceResolver serviceResourceResolver, boolean ignoreRSGAutomatedCUGs, boolean useMetadata) throws RepositoryException;

	/**
	 *
	 * @param currentUser
	 * @param getExclusions
	 * @param serviceResourceResolver
	 * @param ignoreRSGAutomatedCUGs
	 * @return
	 * @throws RepositoryException
	 */
	Map<String, HashSet<String>> getAllowedPaths(SlingHttpServletRequest request, List<String> pathsToLookIn, Authorizable currentUser, boolean getExclusions, ResourceResolver serviceResourceResolver, boolean ignoreRSGAutomatedCUGs, List<String> requireOneTagFields, Map<String, List<String>> tagValuesFilter, boolean useMetadata) throws RepositoryException;

	/**
	 *
	 * @param currentUser
	 * @param allowedPaths
	 * @param groupIds
	 * @return
	 * @throws RepositoryException
	 */
	HashSet<String> getAllowedPathExclusions(Authorizable currentUser, HashSet<String> allowedPaths, HashSet<String> groupIds, ResourceResolver serviceResourceResolver) throws RepositoryException;

	/**
	 *
	 * @param currentUser
	 * @return
	 * @throws RepositoryException
	 */
	HashSet<String> getRSGPropertyIdsUserHasAccessTo(Authorizable currentUser) throws RepositoryException;

	/**
	 *
	 * @param path
	 * @return
	 * @throws RepositoryException
	 */
	LinkedHashMap<String, String[]> getRsgIdsOnFolders(String path, ResourceResolver serviceResourceResolver) throws RepositoryException;

	/**
	 * @param path
	 * @return
	 * @throws RepositoryException
	 */
	JsonObject getAppliedGroupsOnFolder(String path, ResourceResolver serviceResourceResolver) throws RepositoryException;

	/**
	 *
	 * @param userOrGroup
	 * @param ignoreRSGAutomatedCUGs
	 * @return
	 * @throws RepositoryException
	 */
	Map<String, String> getRecursiveGroupIdsAndDisplayNames(Authorizable userOrGroup, boolean ignoreRSGAutomatedCUGs) throws RepositoryException;

	/**
	 *
	 * @param request
	 * @param runModesConfig
	 * @throws RepositoryException
	 */
	SortedMap<String, SortedSet<String>> getIPFamiliesPropertiesndAssetTypesForUser(List<String> requireOneTagFields, Map<String, List<String>> tagValuesFilter, final SlingHttpServletRequest request, final SlingHttpServletResponse response, RunModesConfig runModesConfig) throws RepositoryException;
}
