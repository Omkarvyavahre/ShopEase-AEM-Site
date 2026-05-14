package com.nbc.ubd.caf.core.models.impl;

import com.adobe.aem.commons.assetshare.components.predicates.AbstractPredicate;
import com.adobe.aem.commons.assetshare.components.predicates.HiddenPredicate;
import com.adobe.aem.commons.assetshare.components.predicates.TagsPredicate;
import com.adobe.aem.commons.assetshare.components.search.SearchConfig;
import com.adobe.aem.commons.assetshare.search.searchpredicates.SearchPredicate;
import com.adobe.aem.commons.assetshare.util.ComponentModelVisitor;
import com.adobe.aem.commons.assetshare.util.PredicateUtil;
import com.adobe.cq.export.json.ComponentExporter;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.commons.servlets.AbstractPredicateServlet;
import com.day.cq.dam.api.DamConstants;
import com.day.cq.search.Predicate;
import com.day.cq.search.PredicateConverter;
import com.day.cq.search.PredicateGroup;
import com.day.cq.search.eval.JcrPropertyPredicateEvaluator;
import com.day.cq.search.eval.RangePropertyPredicateEvaluator;
import com.day.cq.wcm.api.Page;
import com.google.common.collect.ImmutableMap;
import com.google.gson.Gson;
import com.nbc.ubd.caf.core.config.CAFFeatureFlagConfig;
import com.nbc.ubd.caf.core.config.CAFSearchConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.models.CustomPagePredicate;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionsModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.services.UserCollectionService;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.oak.spi.namespace.NamespaceConstants;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Exporter;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.factory.ModelFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;
import java.io.UnsupportedEncodingException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Model(adaptables = { SlingHttpServletRequest.class }, adapters = { CustomPagePredicate.class,
		ComponentExporter.class }, resourceType = {
		"caf/components/asset-share-commons/search/results" }, defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
@Exporter(name = "jackson", extensions = { "json" })
public class CustomSearchPagePredicateImpl extends AbstractPredicate implements CustomPagePredicate {
	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private static final int MAX_LIMIT = 1000;

	private static final int DEFAULT_LIMIT = 50;

	@Inject
	@Required
	private transient RunModesConfig runModesConfig;

	@Inject
	@Required
	private transient CAFSearchConfig cafSearchConfig;

	@Inject
	@Required
	private transient CAFFeatureFlagConfig cafFeatureFlagConfig;

	@Inject
	@Required
	private transient CAFPermissionsService cafPermissionsService;

	@Inject
	@Required
	private transient JobManager jobManager;

	@Inject
	@Required
	private transient UserPreferencesService userPreferencesService;

	@Inject
	@Required
	private transient UserCollectionService userCollectionService;

	@Self
	@Required
	SlingHttpServletRequest request;

	@SlingObject
	private SlingHttpServletResponse response;

	@SlingObject
	private ResourceResolver resourceResolver;

	@Inject
	@Required
	private Page currentPage;

	@Self
	@Required
	private SearchConfig searchConfig;

	@OSGiService
	private ModelFactory modelFactory;

	@OSGiService
	private List<SearchPredicate> searchPredicates;

	@Getter
	String searchType;

	@Getter
	List<String> userPreferenceTagPaths = new ArrayList<>();

	@Getter
	boolean showComponent = true;

	@Getter
	Collection<String> searchPaths;

	@PostConstruct
	protected void init() {
		logger.trace("inside init()");

		String userId = resourceResolver.getUserID();

		long start = System.currentTimeMillis();
		// check preferences if this is on the home page
		if (CAFUtils.isFromHomePage(request)) {

			if (!(runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
					&& request.getRequestURI().contains("/editor.html/"))) {

				AzureUserPreferencesModel userPreferencesModel = userPreferencesService.getUserPreferences(null, resourceResolver.adaptTo(Session.class), request, response);
				if (null != userPreferencesModel) {
					Collection<AzureUserPreferenceModel> preferences = userPreferencesModel.getUserPreferences();

					showComponent = !userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.SHOW_FULL_IP_LIST.name(), preferences).equalsIgnoreCase("off");
				}
			}
		}
		logger.debug("timer: retrieved preferences in {} ms for {}", System.currentTimeMillis() - start, userId);

		if (showComponent) {
			// set searchType
			Resource child = currentPage.getContentResource("root/main/responsivegrid/results");
			String _searchType = child.getValueMap().get("caf-search-type", String.class);
			searchType = StringUtils.isEmpty(_searchType) ? DamConstants.NT_DAM_ASSET : _searchType;

			// primary init
			start = System.currentTimeMillis();
			initPredicate(this.request, null);
			logger.debug("timer: completed initPredicate in {} ms for {}", System.currentTimeMillis() - start, userId);

			logger.trace("End of init()");
		}
	}

	public String getName() {
		return PredicateConverter.GROUP_PARAMETER_PREFIX;
	}

	public boolean isReady() {
		return true;
	}

	public String getOrderBy() {
		String value = PredicateUtil.getParamFromQueryParams(this.request, "orderby");
		return (String) StringUtils.defaultIfBlank(value, this.searchConfig.getOrderBy());
	}

	public String getOrderBySort() {
		String value = PredicateUtil.getParamFromQueryParams(this.request, "orderby.sort");
		return (String) StringUtils.defaultIfBlank(value, this.searchConfig.getOrderBySort());
	}

	private boolean isOrderByCase() {
		if (StringUtils.isBlank(PredicateUtil.getParamFromQueryParams(this.request, "orderby")))
			return this.searchConfig.isOrderByCase();
		String value = PredicateUtil.getParamFromQueryParams(this.request, "orderby.case");
		return !"ignore".equals(value);
	}

	public int getLimit() {
		RequestParameter requestParameter = this.request.getRequestParameter("p.limit");
		int limit = Integer.MIN_VALUE;
		if (requestParameter != null)
			try {
				limit = Integer.parseInt(requestParameter.getString());
			} catch (NumberFormatException numberFormatException) {
			}
		int scLimit = this.searchConfig.getLimit();
		if (limit == Integer.MIN_VALUE || limit < scLimit)
			limit = scLimit;
		if (limit > MAX_LIMIT)
			return MAX_LIMIT;
		if (limit < 1)
			return DEFAULT_LIMIT;
		return limit;
	}

	public int getOffset() {
		RequestParameter requestParameter = this.request.getRequestParameter("p.offset");
		int offset = 0;
		if (requestParameter != null)
			try {
				offset = Integer.parseInt(requestParameter.getString());
			} catch (NumberFormatException numberFormatException) {
			}
		return offset;
	}

	public String getGuessTotal() {
		return this.searchConfig.getGuessTotal();
	}

	public List<String> getPaths() {
		return this.getPaths(false);
	}

	private List<String> getPaths(boolean returnAdminDebug) {
		if (returnAdminDebug) {
			return this.searchConfig.getPaths();
		} else {
			List<String> paths = new ArrayList<>();
			for (String path : this.searchConfig.getPaths()) {
				if (!path.equalsIgnoreCase(CAFConstants.ADMIN_DEBUG)) {
					paths.add(path);
				}
			}
			return paths;
		}
	}

	public PredicateGroup getPredicateGroup() {
		return getPredicateGroup(new CustomPagePredicate.ParamTypes[0]);
	}

	public PredicateGroup getPredicateGroup(CustomPagePredicate.ParamTypes... excludeParamTypes) {

		logger.trace("inside getPredicateGroup()");

		PredicateGroup root = new PredicateGroup();

		PredicateGroup parameterGroup = new PredicateGroup(PredicateConverter.GROUP_PARAMETER_PREFIX);

		String collectionName = CAFUtils.AzureUserCollections.GetCollectionNameFromQueryString(this.request);

		// type
		if (StringUtils.isEmpty(collectionName)) {
			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.NODE_TYPE)) {
				addTypeAsPredicate(root);
			}
		}

		// path(s)
		boolean isFoldersSearch = false;
		boolean isPagesSearch = false;
		boolean doSecurityTrimming = true;

		Session userSession = this.request.getResourceResolver().adaptTo(Session.class);
		assert userSession != null;
		String userId = userSession.getUserID();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			String type = CAFUtils.getTypeAsString(root);

			Map<String, String> queryString = CAFUtils.splitQueryString(this.request.getQueryString());

			// assets search
			if (StringUtils.isEmpty(type) || type.equals(DamConstants.NT_DAM_ASSET)) {
				boolean addPaths = true;

				// if this is a request for a collection's assets, add all the collection's
				// assets to the query, as asset paths
				if (StringUtils.isNotEmpty(collectionName)) {
					AzureUserCollectionsModel collectionsModel = CAFUtils.AzureUserCollections.GetAzureUserCollections(request, response, userCollectionService);

					Collection<String> collectionPaths = CAFUtils.AzureUserCollections.GetAzureUserCollectionAssetPath(collectionName, collectionsModel);

					Map<String, String> pathsParams = new ConcurrentHashMap<>();
					int pathCounter = 101;
					for (String collectionPath : collectionPaths) {
						pathsParams.put(pathCounter + "_path", collectionPath);
						pathsParams.put(pathCounter + "_path.exact", "true");

						pathCounter++;
					}

					if (pathsParams.isEmpty()) {
						// collection is empty. effectively nullify search by using a path that doesn't exist
						final String non_existing_path = "/content/dam/caf/en/non_existing_path";

						pathsParams.put(pathCounter + "_path", non_existing_path);
						pathsParams.put(pathCounter + "_path.exact", "true");
					}

					doSecurityTrimming = false;

					PredicateGroup paths = new PredicateGroup();
					paths.setAllRequired(false);
					paths.addAll(PredicateConverter.createPredicates(pathsParams));

					root.add(paths);

				} else {
					// skip adding paths to query, if config specifies. This allows global searches from
					// the interior search pages (e.g., /en/search.html) without remaining scoped down to
					// the path in the querystring "paths" variable
					if (cafSearchConfig.isIgnoreSearchPaths()) {
						if (queryString.containsKey("fulltext") && queryString.containsKey("paths") && queryString.size() > 1) {
							addPaths = false;
						}
					}
					if (addPaths) {

						Map<String, String> pathsParams = getPathParams(queryString);

						if (!pathsParams.isEmpty()) {
							doSecurityTrimming = false;

							PredicateGroup paths = new PredicateGroup();
							paths.setAllRequired(false);
							paths.addAll(PredicateConverter.createPredicates(pathsParams));

							root.add(paths);
						}
					}
				}

				// find assets that are flagged as featured on any tag
				addFeaturedForTagsParamAsPredicate(root);

				// folders search
			} else if (type.equals("sling:Folder")) {

				isFoldersSearch = true;
				doSecurityTrimming = false;

				Map<String, String> pathsParams = new ConcurrentHashMap<>();
				pathsParams.put("path", CAFConstants.CAF_DAM_ROOT + "/en");

				PredicateGroup paths = new PredicateGroup();
				paths.addAll(PredicateConverter.createPredicates(pathsParams));
				root.add(paths);
			}

			// pages search
			else if (type.equals("cq:Page")) {
				isPagesSearch = true;
				doSecurityTrimming = false;

				Map<String, String> pathsParams = new ConcurrentHashMap<>();
				pathsParams.put("path", "/content/asset-share-commons/en/announcements");

				PredicateGroup paths = new PredicateGroup();
				paths.addAll(PredicateConverter.createPredicates(pathsParams));
				root.add(paths);
			}

			if (doSecurityTrimming) {
				addPathsAndRSGPropertyIdsAsPredicateGroupForSecurityTrimmingPreQueryExecution(root, userId, serviceResourceResolver);
			}

			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.ORDERBY))
				addOrderByAsPredicate(root);
			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.HIDDEN_PREDICATES)) {
				addHiddenPredicatesAsPredicateGroups(root);

				if (isFoldersSearch) {
					addFolderSearchHiddenPredicates(root);
				}
			}
			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.SEARCH_PREDICATES)) {
				addStandardStatusOnlyPredicate(root); // CAF suspended / archived / no value assets removed from search results
				addStandardQueryParamsAsPredicate(root);
				addSearchPredicateAsPredicateGroups(root);
				addTagsFacetExtractorsAsPredicateGroup(root, this.currentPage);
				addDaysLimitAsParameterPredicate(root, this.currentPage);
			}

			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.OFFSET))
				addOffsetAsParameterPredicate(parameterGroup);
			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.LIMIT))
				addLimitAsParameterPredicate(parameterGroup);
			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.GUESS_TOTAL))
				addGuessTotalAsParameterPredicate(parameterGroup);
			if (!ArrayUtils.contains(excludeParamTypes, CustomPagePredicate.ParamTypes.FACETSTRATEGY))
				if (!isFoldersSearch && !isPagesSearch) {
					if (StringUtils.isEmpty(CAFUtils.AzureUserCollections.GetCollectionNameFromQueryString(this.request))) {
						addFacetStrategyAsParameterPredicate(parameterGroup);
					}
				}
			if (!ArrayUtils.contains(excludeParamTypes, ParamTypes.EMBARGOEND))
				addEmbargoEndAsParameterPredicate(root);
			if (!ArrayUtils.contains(excludeParamTypes, ParamTypes.EMBARGOENDPOD))
				addEmbargoEndPodAsParameterPredicate(root);

			// add user preference IP
			if (userPreferenceTagPaths.size() > 0) {
				addUserPreferenceIP(root);
			}

		} catch (RepositoryException e) {
			logger.error("error in deriving pre-assets-query trimming query for user " + userId, e);
		} catch (UnsupportedEncodingException e) {
			logger.error("error getting querystring: ", e);
		}

		root.add((Predicate) parameterGroup);
		logger.trace("End of getPredicateGroup() {}", root);
		return root;
	}

	private Map<String, String> getPathParams(Map<String, String> queryString) {
		Map<String, String> pathsParams = new ConcurrentHashMap<>();

		if (queryString.containsKey("paths")) {
			String queryPaths = queryString.get("paths");
			if (!StringUtils.isEmpty(queryPaths)) {
				String[] queryPathsArray = queryPaths.split(";");

				int pathCounter = 100;

				for (String queryPath : queryPathsArray) {
					if (!queryPath.startsWith(CAFConstants.CAF_DAM_ROOT + "/en/")) {
						queryPath = CAFConstants.CAF_DAM_ROOT + "/en/" + queryPath;
					}
					Resource _resource = this.request.getResourceResolver().getResource(queryPath);
					if (null == _resource) {
						logger.error("cannot validate sr querystring value as a valid AEM content path: {}", queryPath);
					} else {
						pathsParams.put(pathCounter++ + "_path", queryPath);
					}
				}
			}
		}

		return pathsParams;
	}

	private void addGuessTotalAsParameterPredicate(PredicateGroup parameterGroup) {
		parameterGroup.addAll((Collection) PredicateConverter
				.createPredicates((Map) ImmutableMap.builder().put("guessTotal", getGuessTotal()).build()));
	}

	private void addOffsetAsParameterPredicate(PredicateGroup parameterGroup) {
		parameterGroup.addAll((Collection) PredicateConverter
				.createPredicates((Map) ImmutableMap.builder().put("offset", String.valueOf(getOffset())).build()));
	}

	private void addLimitAsParameterPredicate(PredicateGroup parameterGroup) {
		parameterGroup.addAll((Collection) PredicateConverter
				.createPredicates((Map) ImmutableMap.builder().put("limit", String.valueOf(getLimit())).build()));
	}

	private void addFacetStrategyAsParameterPredicate(PredicateGroup parameterGroup) {
		parameterGroup.addAll((Collection) PredicateConverter
				.createPredicates((Map) ImmutableMap.builder().put(Predicate.PARAM_FACET_STRATEGY, NamespaceConstants.PREFIX_OAK).build()));
	}

	private void addStandardQueryParamsAsPredicate(PredicateGroup root) throws UnsupportedEncodingException {
		Map<String, String> queryParams = CAFUtils.splitQueryString(this.request.getQueryString());

		Map<String, String> dateParams = new HashMap<>();

		for (Map.Entry<String, String> entry : queryParams.entrySet()) {
			if (entry.getKey().matches("\\d+_group\\.daterange\\..+")) {
				dateParams.put(entry.getKey(), entry.getValue());
			}
		}

		if (!dateParams.isEmpty()) {
			root.add(PredicateGroup.create(dateParams));
		}
	}

	private void addSearchPredicateAsPredicateGroups(PredicateGroup root) {
		for (SearchPredicate searchPredicate : getSearchPredicates()) {
			PredicateGroup global = new PredicateGroup();
			global.addAll((Collection) searchPredicate.getPredicateGroup(this.request));
			root.add((Predicate) global);
		}
	}

	private void addHiddenPredicatesAsPredicateGroups(PredicateGroup root) {
		logger.trace("Entered addHiddenPredicatesAsPredicateGroups()");

		for (HiddenPredicate hiddenPredicate : getHiddenPredicates(this.currentPage)) {
			PredicateGroup hidden = new PredicateGroup();
			hidden.addAll((Collection) hiddenPredicate.getPredicateGroup());
			root.add((Predicate) hidden);
		}
	}

	private void addFolderSearchHiddenPredicates(PredicateGroup root) {
		logger.trace("Entered addFolderSearchHiddenPredicates()");

		PredicateGroup group = new PredicateGroup();
		String property = CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_SHOW_ON_HOMEPAGE;

		// add show on homepage property
		Map<String, String> params = new ConcurrentHashMap<>();
		params.put("1_property", property);
		params.put("1_property.operation", JcrPropertyPredicateEvaluator.OP_EQUALS);
		params.put("1_property.value", "true");
		group.addAll(PredicateConverter.createPredicates(params));

		root.add(group);
	}

	private void addStandardStatusOnlyPredicate(PredicateGroup root) {

		String type = CAFUtils.getTypeAsString(root);
		if (!StringUtils.isEmpty(type) && type.equals(DamConstants.NT_DAM_ASSET)) {

			//predicate group
			PredicateGroup group = new PredicateGroup();

			String property = CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_ASSET_STATE;

			Map<String, String> params = new ConcurrentHashMap<>();
			params.put("1_property", property);
			params.put("1_property.operation", JcrPropertyPredicateEvaluator.OP_EQUALS);
			params.put("1_property.value", CAFConstants.STATE_STANDARD);
			group.addAll(PredicateConverter.createPredicates(params));

			root.add(group);
		}
	}

	private void addFeaturedForTagsParamAsPredicate(PredicateGroup root) {
		PredicateGroup group = new PredicateGroup();

		String[] selectors = request.getRequestPathInfo().getSelectors();
		if (Arrays.asList(selectors).contains("featured")) {

			String property = CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_FEATURED_FOR_TAGS;

			Map<String, String> params = new ConcurrentHashMap<>();
			params.put("1_property", property);
			params.put("1_property.operation", "exists");
			params.put("1_property.value", "true");

			group.addAll(PredicateConverter.createPredicates(params));

			root.add(group);
		}
	}

	private void addDaysLimitAsParameterPredicate(PredicateGroup root, Page currentPage) {
		int numdays = getDaysThreshold(currentPage);
		if (numdays != Integer.MIN_VALUE) {
			PredicateGroup outerGroup = new PredicateGroup();
			outerGroup.setAllRequired(false);

			PredicateGroup innerGroup1 = new PredicateGroup();
			PredicateGroup innerGroup2 = new PredicateGroup();
			PredicateGroup innerGroup3 = new PredicateGroup();

			Map<String, String> innerParams = new HashMap<>();
			innerParams.put("relativedaterange.property", JcrConstants.JCR_CREATED);
			innerParams.put("relativedaterange." + RangePropertyPredicateEvaluator.LOWER_BOUND, "-" + numdays + "d");
			innerGroup1.addAll(PredicateConverter.createPredicates(innerParams));

			innerParams = new HashMap<>();
			innerParams.put("relativedaterange.property", "jcr:content/jcr:lastModified");
			innerParams.put("relativedaterange." + RangePropertyPredicateEvaluator.LOWER_BOUND, "-" + numdays + "d");
			innerGroup2.addAll(PredicateConverter.createPredicates(innerParams));

			innerParams = new HashMap<>();
			innerParams.put("relativedaterange.property", "jcr:content/cq:lastReplicated_publish");
			innerParams.put("relativedaterange." + RangePropertyPredicateEvaluator.LOWER_BOUND, "-" + numdays + "d");
			innerGroup3.addAll(PredicateConverter.createPredicates(innerParams));

			outerGroup.add(innerGroup1);
			outerGroup.add(innerGroup2);
			outerGroup.add(innerGroup3);

			root.add(outerGroup);
		}
	}

	private void addEmbargoEndAsParameterPredicate(PredicateGroup root) {

		// TODO: REMOVE ADMIN FEATURE FLAG AFTER TESTING IN PROD
		if (cafSearchConfig.isEmbargo_enabled()
				|| isAdminDebugSession()) {
			PredicateGroup outerGroup = new PredicateGroup();

			PredicateGroup innerGroup1 = new PredicateGroup();

			Map<String, String> innerParams = new HashMap<>();
			innerParams.put("relativedaterange.property", CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_EMBARGOEND);
			innerParams.put("relativedaterange." + RangePropertyPredicateEvaluator.UPPER_BOUND, "0d");
			innerGroup1.addAll(PredicateConverter.createPredicates(innerParams));

			outerGroup.add(innerGroup1);

			root.add(outerGroup);
		}
	}

	private void addEmbargoEndPodAsParameterPredicate(PredicateGroup root) {

		if (cafSearchConfig.isEmbargo_pod_enabled()) {
			PredicateGroup outerGroup = new PredicateGroup();
			outerGroup.setAllRequired(false);

			PredicateGroup innerGroup1 = new PredicateGroup();

			Map<String, String> innerParams = new HashMap<>();
			innerParams.put("relativedaterange.property", CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_EMBARGOEND_POD);
			innerParams.put("relativedaterange." + RangePropertyPredicateEvaluator.UPPER_BOUND, "0d");
			innerGroup1.addAll(PredicateConverter.createPredicates(innerParams));

			outerGroup.add(innerGroup1);

			root.add(outerGroup);
		}
	}

	final int getDaysThreshold(Page currentPage) {
		int days = Integer.MIN_VALUE;
		try {
			Resource child = currentPage.getContentResource().getChild("root/main/responsivegrid/results");
			days = Integer.parseInt(child.getValueMap().get("whats-new-numdays", String.valueOf(days)));
		} catch (NumberFormatException numberFormatException) {
		}
		return days;
	}

	private void addTagsFacetExtractorsAsPredicateGroup(PredicateGroup root, Page page) {

		if (cafSearchConfig.isFacets_enabled()) {

			ComponentModelVisitor<TagsPredicate> visitor = new ComponentModelVisitor(this.request, this.modelFactory,
					new String[]{"caf/components/asset-share-commons/search/tags"}, TagsPredicate.class);
			visitor.accept(page.getContentResource());

			// add properties for facet counts
			final String PROPERTY_PREFIX = "_property";
			final String FACET_PREFIX = "_property.extractFacet";
			int tagNumber = 1;

			Map<String, String> params = new ConcurrentHashMap<>();

			Collection<TagsPredicate> models = visitor.getModels();
			HashSet<String> usedToCheckExistence = new HashSet<>();

			for (TagsPredicate tagsPredicate : models) {
				//EXAMPLE:
				//2_property.property:jcr:content/metadata/caf:character
				//2_property.extractFacet:true

				String tagPath = tagsPredicate.getProperty().replaceAll("\\./", "");

				if (!usedToCheckExistence.contains(tagPath)) {
					usedToCheckExistence.add(tagPath);
					params.put(tagNumber + PROPERTY_PREFIX, tagPath);
					params.put(tagNumber + FACET_PREFIX, "true");
					tagNumber++;
				}
			}

			String type = CAFUtils.getTypeAsString(root);
			if (!StringUtils.isEmpty(type) && type.equals(DamConstants.NT_DAM_ASSET)) {
				// explicity add dc:format
				params.put(tagNumber + PROPERTY_PREFIX, "jcr:content/metadata/dc:format");
				params.put(tagNumber + FACET_PREFIX, "true");
			}

			root.add(PredicateGroup.create(params));

		}
	}

	private void addUserPreferenceIP(PredicateGroup root) {

		boolean hasIPFamilies = false;
		boolean hasProperties = false;

		PredicateGroup ip = new PredicateGroup();

		Map<String, String> params = new ConcurrentHashMap<>();

		// IP Family preferences
		int counter = 1;
		for (String userPreferenceTagPath : userPreferenceTagPaths) {
			if (StringUtils.isNotEmpty(userPreferenceTagPath) && userPreferenceTagPath.contains("/ip-family/")) {
				hasIPFamilies = true;

				String[] parts =  userPreferenceTagPath.split("/");
				params.put("1_property." + counter + "_value", "caf-tags:ip-family/" + parts[parts.length - 1]);

				counter++;
			}
		}
		if (hasIPFamilies) {
			params.put("1_property", CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_IPFAMILY);
		}

		// Properties preferences
		counter = 1;
		for (String userPreferenceTagPath : userPreferenceTagPaths) {
			if (StringUtils.isNotEmpty(userPreferenceTagPath) && userPreferenceTagPath.contains("/property/")) {
				hasProperties = true;

				String[] parts =  userPreferenceTagPath.split("/");
				params.put("2_property." + counter + "_value", "caf-tags:property/" + parts[parts.length - 1]);

				counter++;
			}
		}
		if (hasProperties) {
			params.put("2_property", CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_PROPERTY);
		}

		if (hasIPFamilies || hasProperties) {
			ip.setAllRequired(false);
			ip.addAll(PredicateConverter.createPredicates(params));

			root.add(ip);
		}
	}

	/**
	 * for SSO users (based on user node path) and for all author instance users,
	 * return the path(s) from the search component. For all other users, return the paths
	 * they have access to based on CUG memberships and CUG folder assignments. Restrict
	 * those paths to paths that respect the paths provided in the authored search component
	 *
	 * @param root the existing root predicate to update.
	 */
	private void addPathsAndRSGPropertyIdsAsPredicateGroupForSecurityTrimmingPreQueryExecution(PredicateGroup root, String userId, ResourceResolver serviceResourceResolver) throws RepositoryException {

		List<String> pageEditorPaths = getPaths();
		Map<String, String> pathsParams = new ConcurrentHashMap<>();
		Map<String, String> rsgPropertyParams = new ConcurrentHashMap<>();
		Map<String, String> excludeParams = new ConcurrentHashMap<>();
		String userPath = "";

		try {
			UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
			assert userManager != null;
			Authorizable currentUser = userManager.getAuthorizable(userId);
			assert currentUser != null;

			userId = currentUser.getID();
			userPath = currentUser.getPath();

			logger.debug("gathering paths for query for user id {} with node {}", userId, userPath);
			logger.debug("feature flag for user {} is {}", userId, CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).name());

			// get paths and rsg id values from the user's profile node, if they exist and are within the specified time window
			HashSet<String> searchPathsOnProfileNode = new HashSet<>();
			HashSet<String> searchRsgIdsOnProfileNode = new HashSet<>();
			HashSet<String> excludedPathsOnProfileNode = new HashSet<>();
			boolean usePropertyValues = false;

			SimpleDateFormat sdf = new SimpleDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT);

			try {
				if (CAFUtils.isFromHomePage(request) && cafSearchConfig.isDo_query_cache()) {
					userId = currentUser.getID();

					logger.debug("started retrieving saved profile query info for {}", userId);

					if (currentUser.hasProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_LASTSAVEDQUERYDATE)) {
						Value[] lastSavedDateValue = currentUser.getProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_LASTSAVEDQUERYDATE);
						if (null != lastSavedDateValue) {
							Calendar lastWrite = lastSavedDateValue[0].getDate();
							if (null != lastWrite) {
								Calendar now = Calendar.getInstance();
								now.add(Calendar.MINUTE, (int) (-1 * cafSearchConfig.getSearch_query_cache_duration_minutes()));
								if (lastWrite.after(now)) {

									usePropertyValues = true;
									logger.debug("user {} profile node last saved date is {}", userId, sdf.format(lastWrite.getTime()));

									if (currentUser.hasProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_ALLOWED_PATHS)) {
										Value[] allowedSearchPathsValues = currentUser.getProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_ALLOWED_PATHS);
										for (Value value : allowedSearchPathsValues) {
											searchPathsOnProfileNode.add(value.getString());
										}
									}
									logger.debug("user {} allowed paths from profile node: {}", userId, searchPathsOnProfileNode);

									if (currentUser.hasProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_EXCLUDED_PATHS)) {
										Value[] excludedSearchPathsValues = currentUser.getProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_EXCLUDED_PATHS);
										for (Value value : excludedSearchPathsValues) {
											excludedPathsOnProfileNode.add(value.getString());
										}
									}
									logger.debug("user {} excluded paths from profile node: {}", userId, excludedPathsOnProfileNode);

									if (currentUser.hasProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_RSGIDS)) {
										Value[] rsgIdsValues = currentUser.getProperty(CAFConstants.PROFILE + CAFConstants.BACKSLASH + CAFConstants.SAVED_SEARCH_RSGIDS);
										for (Value value : rsgIdsValues) {
											searchRsgIdsOnProfileNode.add(value.getString());
										}
									}
									logger.debug("user {} rsg ids from profile node: {}", userId, searchRsgIdsOnProfileNode);

								}
							}
						}
					}
					logger.debug("finished retrieving saved profile query info for {}", userId);

					if (usePropertyValues) {
						logger.debug("started assigning profile values to variables for {}", userId);
						if (!searchPathsOnProfileNode.isEmpty()) {
							int i = 0;
							for (String path : searchPathsOnProfileNode) {
								pathsParams.put(i++ + CAFConstants.UNDERSCORE + AbstractPredicateServlet.PATH_PARAM, path);
							}
						}

						if (!excludedPathsOnProfileNode.isEmpty()) {
							int i = 0;
							for (String path : excludedPathsOnProfileNode) {
								excludeParams.put(i++ + CAFConstants.SEARCH_PREDICATE_EXCLUDEPATHS_SUFFIX, path);
							}
						}

						if (!searchRsgIdsOnProfileNode.isEmpty()) {
							int j = 0;
							rsgPropertyParams.put(JcrPropertyPredicateEvaluator.PROPERTY, CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY);

							for (String allowedRSGPropertyId : searchRsgIdsOnProfileNode) {
								rsgPropertyParams.put(JcrPropertyPredicateEvaluator.PROPERTY + CAFConstants.DOT
										+ j++ + CAFConstants.UNDERSCORE + JcrPropertyPredicateEvaluator.VALUE, allowedRSGPropertyId);
							}
						}
						logger.debug("finished assigning profile values to variables for {}", userId);
					}
				}

			} catch (RepositoryException | IllegalArgumentException e) {
				logger.warn("could not read from user's properties for " + currentUser.getID(), e);
			}

			// 1: author instance and SSO users
			// if paths and rsg ids are empty from profile node, run full logic
			if (pathsParams.isEmpty()) {

				// need an administrative resolver to iterate user's groups
				Group ssoDefaultGroup = (Group) userManager.getAuthorizable(CAFConstants.CAF_DEFAULT_SSO_GROUP_ID);

				userPath = currentUser.getPath();
				userId = currentUser.getID();

				// 1: SSO and author instance users. All users if external queries is disabled in config.
				if (!cafSearchConfig.isDo_external_user_queries()
						|| runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
						/*|| userPath.contains(CAFConstants.SSO_USERS_INTERMEDIATE_PATH)
						|| (null != ssoDefaultGroup
						&& CAFUtils.UserAndGroupUtils.recursiveIsMember(ssoDefaultGroup, currentUser))  //ssoDefaultGroup.isMember(currentUser))*/
				) {

					logger.debug("getting query in sso/author user logic for user {}", userId);

					if (CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).equals(CAFConstants.FEATURE_FLAG.VERSION1)) {

						// set allowed paths for SSO / author users
						addPageEditorPathsAsParams(pageEditorPaths, pathsParams);

						// get exclude params
						getExcludeParams(excludeParams, null);

					}

					else if (CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).equals(CAFConstants.FEATURE_FLAG.VERSION2)) {

						int i = 0;

						Map<String, HashSet<String>> allowedAndExcludedPaths = getFoldersUserHasAccessToViaCUGs(pageEditorPaths, currentUser, serviceResourceResolver);

						for (String allowedPath : allowedAndExcludedPaths.get(CAFConstants.ALLOWED_PATHS)) {
							for (String pageEditorPath : pageEditorPaths) {
								if (allowedPath.equals(pageEditorPath) || allowedPath.startsWith(pageEditorPath)) {
									pathsParams.put(i++ + CAFConstants.UNDERSCORE + AbstractPredicateServlet.PATH_PARAM, allowedPath);
									break;
								} else {
									logger.warn("allowed path not in paths from page editor. allowed path: {}", allowedPath);
								}
							}
						}

						// get exclude params
						getExcludeParams(excludeParams, allowedAndExcludedPaths.get(CAFConstants.EXCLUDED_PATHS));
					}
				}


				// 2: all other users (OAuth users)
				else {

					logger.debug("getting query in non sso/author user logic for user {}", userId);

					long startTime = System.currentTimeMillis();

					int i = 0;

					//
					// add paths based on user's access to property folders
					Map<String, HashSet<String>> allowedAndExcludedPaths = getFoldersUserHasAccessToViaCUGs(pageEditorPaths, currentUser, serviceResourceResolver);

					for (String allowedPath : allowedAndExcludedPaths.get(CAFConstants.ALLOWED_PATHS)) {
						for (String pageEditorPath : pageEditorPaths) {
							if (allowedPath.equals(pageEditorPath) || allowedPath.startsWith(pageEditorPath)) {
								pathsParams.put(i++ + CAFConstants.UNDERSCORE + AbstractPredicateServlet.PATH_PARAM, allowedPath);
								break;
							} else {
								logger.warn("allowed path not in paths from page editor. allowed path: {}", allowedPath);
							}
						}
					}

					//
					// get exclude params
					getExcludeParams(excludeParams, allowedAndExcludedPaths.get(CAFConstants.EXCLUDED_PATHS));

					//
					// add any RSG property ids to the query
					if (cafSearchConfig.isFilter_by_rsg_ids()) {

						logger.debug("filtering by rsg ids for {}", userId);

						try {
							i = 0;
							for (String allowedRSGPropertyId : getRSGPropertyIdsUserHasAccessTo(currentUser)) {
								if (i == 0) {
									rsgPropertyParams.put(JcrPropertyPredicateEvaluator.PROPERTY, CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY);
								}
								rsgPropertyParams.put(JcrPropertyPredicateEvaluator.PROPERTY + CAFConstants.DOT
										+ i++ + CAFConstants.UNDERSCORE + JcrPropertyPredicateEvaluator.VALUE, allowedRSGPropertyId);

								if (cafSearchConfig.isDo_query_cache()) {
									searchRsgIdsOnProfileNode.add(allowedRSGPropertyId);
								}
							}
						} catch (RepositoryException e) {
							logger.error("error in getting RSG query parts for user " + userId, e);
						}
					}

					long runTime = System.currentTimeMillis() - startTime;
					logger.debug("timer: trimming logic: {} ms for {}", runTime, userId);


					// adjust path params, if none were found
					if (pathsParams.size() == 0) {
						if (rsgPropertyParams.size() > 0) {
							// set paths to those provided with the component
							addPageEditorPathsAsParams(pageEditorPaths, pathsParams);

						} else {
							// effectively nullify the query to prevent any unintended access
							pathsParams = new HashMap<>();
							pathsParams.put(AbstractPredicateServlet.PATH_PARAM, "/CAF-intentional-false-path/no-rsg-paths-found-on-users-groups-properties/effectively-denying-query");
							logger.warn("user {} not in a group that has a mapped property folder path", userId);
						}
					}
				}

				// populate values to be saved on user's profile node as a cache
				if (CAFUtils.isFromHomePage(request) && cafSearchConfig.isDo_query_cache()) {
					for (Map.Entry<String, String> entry : pathsParams.entrySet()) {
						searchPathsOnProfileNode.add(entry.getValue());
					}

					for (Map.Entry<String, String> entry : excludeParams.entrySet()) {
						excludedPathsOnProfileNode.add(entry.getValue());
					}

					for (Map.Entry<String, String> entry : rsgPropertyParams.entrySet()) {
						searchRsgIdsOnProfileNode.add(entry.getValue());
					}

					// start async job to save values to user node
					startSaveToProfileNodeJob(userId, userPath, searchPathsOnProfileNode, excludedPathsOnProfileNode, searchRsgIdsOnProfileNode);
					logger.debug("sent profile node save message to job for user {}", userId);
				}
			}
		} catch (RepositoryException e) {
			throw e;
		}

		// construct predicates in the best fit manner
		PredicateGroup topLevelGroup = new PredicateGroup();

		PredicateGroup paths = new PredicateGroup();
		paths.setAllRequired(false);

		paths.addAll(PredicateConverter.createPredicates(pathsParams));


		if (rsgPropertyParams.size() > 0) {

			PredicateGroup rsgProperties = new PredicateGroup();
			rsgProperties.setAllRequired(false);
			rsgProperties.addAll(PredicateConverter.createPredicates(rsgPropertyParams));

			if (CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).equals(CAFConstants.FEATURE_FLAG.VERSION1)
					|| CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).equals(CAFConstants.FEATURE_FLAG.VERSION2)
					|| CAFUtils.getFeatureVersion(request, cafFeatureFlagConfig.getFeature_flag()).equals(CAFConstants.FEATURE_FLAG.VERSION3)) {

				topLevelGroup.setAllRequired(false);

			} else {

				topLevelGroup.setAllRequired(true);

			}

			topLevelGroup.add((Predicate) paths);
			topLevelGroup.add((Predicate) rsgProperties);

			root.add((Predicate) topLevelGroup);

		} else {

			// paths only
			root.add((Predicate) paths);

		}

		if (!excludeParams.isEmpty()) {
			PredicateGroup excludePaths = new PredicateGroup();
			excludePaths.addAll(PredicateConverter.createPredicates(excludeParams));
			root.add((Predicate) excludePaths);
		}
	}

	private void startSaveToProfileNodeJob(String userId, String userPath, HashSet<String> searchPathsOnProfileNode, HashSet<String> excludedPathsOnProfileNode, HashSet<String> searchRsgIdsOnProfileNode) {

		Map<String, Object> message = new HashMap<>();
		message.put(CAFConstants.USER_ID, userId);
		message.put(CAFConstants.USER_NODE_PATH, userPath);
		message.put(CAFConstants.SEARCH_PATHS, new Gson().toJson(searchPathsOnProfileNode));
		message.put(CAFConstants.EXCLUDED_PATHS, new Gson().toJson(excludedPathsOnProfileNode));
		message.put(CAFConstants.RSG_IDS, new Gson().toJson(searchRsgIdsOnProfileNode));

		jobManager.addJob(CAFConstants.TOPIC_SAVE_SEARCH_INFO_TO_PROFILE_NODE, message);
	}

	private Map<String, String> getExcludeParams(Map<String, String> excludeParams, HashSet<String> excludedPaths) {
		int iExclude = 0;
		if (cafSearchConfig.isAdd_default_asc_excluded_paths()) {
			excludeParams.put(iExclude++ + "_excludepaths", "(.*)?(jcr:content|rep:policy)(/.*)?");
		}

		// TODO: REMOVE ADMIN FEATURE FLAG AFTER TESTING IN PROD
		if (cafSearchConfig.isDo_query_excluded_paths() && null != excludedPaths) {
			for (String path : excludedPaths) {
				excludeParams.put(iExclude++ + "_excludepaths", path);
			}
		}

		return excludeParams;
	}

	private Map<String, String> addPageEditorPathsAsParams(List<String> pageEditorPaths, Map<String, String> params) {
		int i = 0;

		for (String path : pageEditorPaths) {
			params.put(i++ + CAFConstants.UNDERSCORE + AbstractPredicateServlet.PATH_PARAM, path);
		}

		return params;
	}

	private Map<String, HashSet<String>> getFoldersUserHasAccessToViaMetadata(List<String> pageEditoPaths, Authorizable currentUser, ResourceResolver serviceResourceResolver) throws RepositoryException {
		long startTime = System.currentTimeMillis();

		// typically, set ignoreRSGAutomatedCUGs to true here. That prevents the potentially many IP folder paths for a user from being added as pah predicates, which is very slow to query.
		// RSG access will be determined separately by querying the caf:rsg-property-ids property that exists directly on assets
		Map<String, HashSet<String>> allowedAndExcludedPaths = cafPermissionsService.getAllowedPaths(this.request, pageEditoPaths, currentUser, false, serviceResourceResolver, cafSearchConfig.isFilter_by_rsg_ids(), null, null, true);

		long runTime = System.currentTimeMillis() - startTime;
		logger.debug("time to get the folder paths user {} belongs to based on group membership and folder CUG assignments via query: {} ms", currentUser.getID(), runTime);

		return allowedAndExcludedPaths;
	}

	private Map<String, HashSet<String>> getFoldersUserHasAccessToViaCUGs(List<String> pageEditorPaths, Authorizable currentUser, ResourceResolver serviceResourceResolver) throws RepositoryException {
		long startTime = System.currentTimeMillis();

		// typically, set ignoreRSGAutomatedCUGs to true here. That prevents the potentially many IP folder paths for a user from being added as pah predicates, which is very slow to query.
		// RSG access will be determined separately by querying the caf:rsg-property-ids property that exists directly on assets
		Map<String, HashSet<String>> allowedAndExcludedPaths = cafPermissionsService.getAllowedPaths(this.request, pageEditorPaths, currentUser, false, serviceResourceResolver, cafSearchConfig.isFilter_by_rsg_ids(), null, null, false);

		long runTime = System.currentTimeMillis() - startTime;
		logger.debug("timer: time to get the folder paths user belongs to based on group membership and folder CUG assignments via query: {} ms for {}", runTime, currentUser.getID());

		return allowedAndExcludedPaths;
	}

	private HashSet<String> getRSGPropertyIdsUserHasAccessTo(Authorizable currentUser) throws RepositoryException {
		long startTime = System.currentTimeMillis();

		HashSet<String> allowedRSGPropertyIds = cafPermissionsService.getRSGPropertyIdsUserHasAccessTo(currentUser);

		long runTime = System.currentTimeMillis() - startTime;
		logger.debug("timer: time to get the rsg property ids a user has access to based on group membership and parsing the RSG property id from their automated property groups: {} ms for {}", runTime, currentUser.getID());

		return allowedRSGPropertyIds;
	}

	private void addTypeAsPredicate(PredicateGroup root) {
		root.addAll((Collection) PredicateConverter
				.createPredicates((Map) ImmutableMap.builder().put("type", searchType).build()));
	}

	private void addOrderByAsPredicate(PredicateGroup root) {
		String type = CAFUtils.getTypeAsString(root);

		if (StringUtils.isEmpty(type)) {
			return;
		}

		if (type.equals(DamConstants.NT_DAM_ASSET)) {
			// Existing logic for DAM assets
			String orderby = this.getOrderBy();

			boolean orderByCase = isOrderByCase();
			boolean addOrderByCase = false;
			if ("nodename".equals(orderby) && !orderByCase) {
				addOrderByCase = true;
			} else if ("nodename".equals(orderby)) {
				orderby = "@jcr:score";
			}

			ImmutableMap.Builder<Object, Object> orderPredicateBuilder = ImmutableMap.builder()
					.put("orderby", orderby)
					.put("orderby.sort", this.getOrderBySort());

			if (addOrderByCase) {
				orderPredicateBuilder.put("orderby.case", "ignore");
			}

			root.addAll(PredicateConverter.createPredicates(orderPredicateBuilder.build()));
		}

		else if ("cq:Page".equals(type)) {
			// Apply last modified ordering for pages search
			ImmutableMap<String, String> orderParams = ImmutableMap.<String, String>builder()
					.put("orderby", "@jcr:created")
					.put("orderby.sort", "desc")
					.build();
			root.addAll(PredicateConverter.createPredicates(orderParams));
		}
	}

	private List<SearchPredicate> getSearchPredicates() {
		List<String> searchPredicateNames = this.searchConfig.getSearchPredicatesNames();
		List<SearchPredicate> matchingSearchPredicates = new ArrayList<>();
		for (String searchPredicateName : searchPredicateNames) {
			Objects.requireNonNull(matchingSearchPredicates);
			this.searchPredicates.stream().filter(gp -> StringUtils.equals(searchPredicateName, gp.getName()))
					.findFirst().ifPresent(matchingSearchPredicates::add);
		}
		return matchingSearchPredicates;
	}

	private Collection<HiddenPredicate> getHiddenPredicates(Page page) {
		ComponentModelVisitor<HiddenPredicate> visitor = new ComponentModelVisitor(this.request, this.modelFactory,
				new String[]{"asset-share-commons/components/search/hidden"}, HiddenPredicate.class);
		visitor.accept(page.getContentResource());

		return visitor.getModels();
	}

	@Deprecated
	public Map<String, String> getParams() {
		return getParams(new CustomPagePredicate.ParamTypes[0]);
	}

	@Deprecated
	public Map<String, String> getParams(CustomPagePredicate.ParamTypes... excludeParamTypes) {
		return PredicateConverter.createMap(getPredicateGroup(excludeParamTypes));
	}

	public String getExportedType() {
		return "caf/components/asset-share-commons/search/results";
	}

	private boolean isAdminDebugSession() {
		return getPaths(true).contains(CAFConstants.ADMIN_DEBUG)
				&& cafFeatureFlagConfig.getFeature_flag_admin_debug().equals(CAFConstants.FEATURE_FLAG.VERSION2.name());
	}

}