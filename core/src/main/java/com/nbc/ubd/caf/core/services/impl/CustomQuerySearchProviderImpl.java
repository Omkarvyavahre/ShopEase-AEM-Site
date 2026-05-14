package com.nbc.ubd.caf.core.services.impl;

import com.adobe.aem.commons.assetshare.search.SearchSafety;
import com.adobe.aem.commons.assetshare.search.UnsafeSearchException;
import com.adobe.aem.commons.assetshare.search.providers.QuerySearchPostProcessor;
import com.adobe.aem.commons.assetshare.search.providers.QuerySearchPreProcessor;
import com.adobe.aem.commons.assetshare.search.providers.SearchProvider;
import com.adobe.aem.commons.assetshare.search.results.AssetResult;
import com.adobe.aem.commons.assetshare.search.results.Result;
import com.adobe.aem.commons.assetshare.search.results.Results;
import com.adobe.aem.commons.assetshare.util.PredicateUtil;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.commons.servlets.AbstractPredicateServlet;
import com.day.cq.dam.api.DamConstants;
import com.day.cq.search.*;
import com.day.cq.search.result.Hit;
import com.day.cq.search.result.SearchResult;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.day.cq.wcm.api.Page;
import com.day.text.Text;
import com.nbc.ubd.caf.core.config.CAFSearchConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.models.CustomPagePredicate;
import com.nbc.ubd.caf.core.pojos.CAFFolderResult;
import com.nbc.ubd.caf.core.services.CustomQuerySearchProvider;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.FeaturedAssetsHelper;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.request.RequestParameterMap;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.models.factory.ModelFactory;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.StreamSupport;

@Component(property = { "service.ranking:Integer=5000" })
@Designate(ocd = CAFSearchConfig.Cfg.class)
public class CustomQuerySearchProviderImpl implements SearchProvider,CustomQuerySearchProvider {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient CAFSearchConfig cafSearchConfig;

    @Reference
    private transient SearchSafety searchSafety;

    @Reference
    private transient QueryBuilder queryBuilder;

    @Reference
    private transient ModelFactory modelFactory;

    @Reference(cardinality = ReferenceCardinality.OPTIONAL)
    private transient QuerySearchPreProcessor querySearchPreProcessor;

    @Reference(cardinality = ReferenceCardinality.OPTIONAL)
    private transient QuerySearchPostProcessor querySearchPostProcessor;

    public boolean accepts(SlingHttpServletRequest request) {
        return true;
    }

    private String resultsBannerSrcUrl;
    private String resultsHeader;

    public Results getResults(SlingHttpServletRequest request) throws UnsafeSearchException, RepositoryException {

        User user = request.getResourceResolver().adaptTo(User.class);
        if (null != user) {

            String userId = user.getID();

            logger.debug("**** Entered getResults() for user {} **** ", userId);
            PredicateGroup root;
            ResourceResolver resourceResolver = request.getResourceResolver();
            Map<String, String> params = getParams(request);

            long start = System.currentTimeMillis();
            if (null != this.querySearchPreProcessor) {
                root = this.querySearchPreProcessor.process(request, params);
            } else {
                root = PredicateGroup.create(params);
            }
            logger.debug("timer: getParams completed in {} ms for {}", System.currentTimeMillis() - start, userId);

            try {
                String strRoot = URLDecoder.decode(root.toURL(), StandardCharsets.UTF_8.name());
                logger.debug("**** Complete Search Query for user {} ***** {}", userId, strRoot);
            } catch (UnsupportedEncodingException e) {
                logger.error("UTF8 decoding error, only impacts logging. Proceeding with query for user {}", userId, e);
            }

            if (!this.searchSafety.isSafe(request.getResourceResolver(), root))
                throw new UnsafeSearchException("Search query will initiate an traversing query for user " + userId);

            Query query = this.queryBuilder.createQuery(root, resourceResolver.adaptTo(Session.class));

            start = System.currentTimeMillis();
            SearchResult searchResult = query.getResult();
            logger.debug("timer: query.getResult() completed in {} ms for {}", System.currentTimeMillis() - start, userId);
            logger.debug("**** search executed for user {} ****", userId);

            start = System.currentTimeMillis();
            debugPostQuery(searchResult);
            logger.debug("timer: debugPostQuery completed in {} ms for {}", System.currentTimeMillis() - start, userId);

            List<Result> results = new ArrayList<>();
            List<CAFFolderResult> folderResults = new ArrayList<>();
            ResourceResolver resourceResolverLeakingReference = null;

            HashMap<String, CAFFolderResult> ipFamilies = new HashMap<>();
            HashMap<String, CAFFolderResult> properties = new HashMap<>();

            boolean isAssetsSearch = true;
            boolean isPagesSearch = false;

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                Session adminSession = serviceResourceResolver.adaptTo(Session.class);
                if (null != adminSession) {
                    String type = CAFUtils.getTypeAsString(root);
                    if (!StringUtils.isEmpty(type) && !type.equals(DamConstants.NT_DAM_ASSET)) {
                        isAssetsSearch = false;
                        if (type.equals("cq:Page")) {
                            isPagesSearch = true;
                        }
                    }

                    // check for collectionName. Is an assets search if collection name exists
                    if (!isAssetsSearch) {
                        Predicate collectionNamePredicate = root.getByName(CAFConstants.COLLECTION_NAME);
                        isAssetsSearch = (null != collectionNamePredicate);
                    }

                    logger.debug("isAssetsSearch: {}", isAssetsSearch);

                    start = System.currentTimeMillis();
                    for (Hit hit : searchResult.getHits()) {
                        if (resourceResolverLeakingReference == null)
                            resourceResolverLeakingReference = hit.getResource().getResourceResolver();
                        try {
                            Resource hitResource = resourceResolver.getResource(hit.getPath());
                            assert hitResource != null;

                            if (isAssetsSearch) {

                                // asset results
                                AssetResult assetSearchResult = this.modelFactory.getModelFromWrappedRequest(request,
                                        hitResource, AssetResult.class);
                                if (assetSearchResult != null)
                                    results.add(assetSearchResult);

                            } else {
                                // folder results for the home page AND for page results
                                CAFFolderResult folderResult = this.modelFactory.getModelFromWrappedRequest(request,
                                        hitResource, CAFFolderResult.class);
                                if (null != folderResult) {

                                    if (isPagesSearch) {
                                        results.add(folderResult);
                                    } else {
                                        // shorten the asset path for the querystring used in the link to the search page.
                                        // Note that all assets are currently under .../en/ regardless of language
                                        if (!StringUtils.isEmpty(folderResult.getPath())) {
                                            folderResult.setPath(folderResult.getPath().replace(CAFConstants.CAF_DAM_ROOT + "/en/", ""));
                                        }

                                        boolean needsToBeAdded = true;

                                        // do roll-ups to an ip-family tile, creating that tile, for properties with an ip family
                                        ValueMap valueMap = folderResult.getProperties();
                                        if (null != valueMap) {
                                            String ipFamilyTagValue = CAFUtils.getStringFromValueMapStringArray(valueMap, CAFConstants.CAF_PROPERTY_IPFAMILY);
                                            String propertyTagValue = CAFUtils.getStringFromValueMapStringArray(valueMap, CAFConstants.CAF_PROPERTY_PROPERTY);

                                            boolean noRollup = false;
                                            if (valueMap.containsKey(CAFConstants.CAF_PROPERTY_HOMEPAGE_NO_IPFAMILY_ROLLUP)) {
                                                noRollup = Boolean.TRUE.equals(valueMap.get(CAFConstants.CAF_PROPERTY_HOMEPAGE_NO_IPFAMILY_ROLLUP, Boolean.class));
                                            }

                                            // ip family folders that the user has access to at that ip family level (e.g., parks, psm)
                                            if (!StringUtils.isEmpty(ipFamilyTagValue) && StringUtils.isEmpty(propertyTagValue)) {
                                                if (ipFamilies.containsKey(ipFamilyTagValue)) {
                                                    CAFFolderResult existingIPFamily = ipFamilies.get(ipFamilyTagValue);
                                                    if (null != existingIPFamily) {
                                                        String existingIPFamilyPath = existingIPFamily.getPath();

                                                        if (!StringUtils.isEmpty(existingIPFamilyPath)) {
                                                            existingIPFamily.setPath(existingIPFamilyPath + ";" + folderResult.getPath());
                                                            needsToBeAdded = false;
                                                        }
                                                    }
                                                } else {
                                                    ipFamilies.put(ipFamilyTagValue, folderResult);
                                                }


                                            } else if (!StringUtils.isEmpty(propertyTagValue) && !noRollup) {

                                                if (StringUtils.isEmpty(ipFamilyTagValue)) {
                                                    // is a property folder with no IP Family. check for pre-existing and append path if exists
                                                    String existingPropertyPath;
                                                    if (properties.containsKey(propertyTagValue)) {
                                                        CAFFolderResult existingProperty = properties.get(propertyTagValue);
                                                        if (null != existingProperty) {
                                                            existingPropertyPath = existingProperty.getPath();

                                                            if (!StringUtils.isEmpty(existingPropertyPath)) {
                                                                existingProperty.setPath(existingPropertyPath + ";" + folderResult.getPath());
                                                                needsToBeAdded = false;
                                                            }
                                                        }

                                                    } else {
                                                        properties.put(propertyTagValue, folderResult);
                                                    }
                                                }

                                                // is a property folder with an IP Family. roll up to an IP Family tile
                                                else {
                                                    String existingIPFamilyPath;
                                                    if (ipFamilies.containsKey(ipFamilyTagValue)) {
                                                        CAFFolderResult existingIPFamily = ipFamilies.get(ipFamilyTagValue);
                                                        if (null != existingIPFamily) {
                                                            existingIPFamilyPath = existingIPFamily.getPath();

                                                            if (!StringUtils.isEmpty(existingIPFamilyPath)) {
                                                                existingIPFamily.setPath(existingIPFamilyPath + ";" + folderResult.getPath());
                                                                needsToBeAdded = false;
                                                            }
                                                        }
                                                    } else {
                                                        // adjust this result to represent the property's ip family
                                                        // work up the tree to get the ip family root folder (based on metadata)
                                                        IPFamily objIpFamily = getIPFamilyInfo(adminSession.getNode(hit.getPath()).getParent(), ipFamilyTagValue);

                                                        if (null != objIpFamily) {
                                                            folderResult.setTitle(objIpFamily.Title);
                                                            folderResult.setPath(objIpFamily.Path);
                                                            folderResult.setThumbnail(objIpFamily.Thumbnail);
                                                        }

                                                        ipFamilies.put(ipFamilyTagValue, folderResult);
                                                    }
                                                }
                                            }
                                        }

                                        if (needsToBeAdded) {
                                            folderResults.add(folderResult);
                                        }
                                    }
                                }
                            }
                        } catch (RepositoryException e) {
                            logger.error("Could not retrieve search result for user " + userId, e);
                        }
                    }
                    logger.debug("timer: processed hits in {} ms for {}", System.currentTimeMillis() - start, userId);

                    // manually sort folder results
                    if (!isAssetsSearch && !isPagesSearch) {
                        List<String> titles = new ArrayList<>();
                        for (CAFFolderResult folderResult : folderResults) {
                            titles.add(folderResult.getTitle() + CAFConstants.STRING_DELIMITER_LEVEL_1 + folderResult.getPath());
                        }

                        titles.sort(String.CASE_INSENSITIVE_ORDER);

                        for (String identifier : titles) {
                            String[] pair = identifier.split(CAFConstants.STRING_DELIMITER_LEVEL_1);
                            String path = pair[1];
                            for (CAFFolderResult folderResult : folderResults) {
                                if (folderResult.getPath().equals(path)) {
                                    results.add(folderResult);
                                    break;
                                }
                            }
                        }
                    }
                }

                debugPostAdaptation(results);

                boolean facets_enabled = cafSearchConfig.isFacets_enabled();

                // get locale
                Locale locale = null;
                Resource resource = resourceResolver.getResource(request.getPathInfo().replaceAll(".html", ""));
                if (resource != null) {
                    Page targetPage = resource.adaptTo(Page.class);
                    if (targetPage != null) {
                        locale = targetPage.getLanguage(true);
                    }
                }

                List<Result> featuredResults = new ArrayList<>();
                List<String> featuredPaths = FeaturedAssetsHelper.getFeaturedPathsFromQueryString(request.getQueryString(), serviceResourceResolver, logger);
                if (!featuredPaths.isEmpty()) {

                    // Copy all the original query params (tags, facets, sorting, etc.)
                    Map<String, String> featuredParams = new HashMap<>(params);

                    // Remove original DAM root path group(s) like 2_group.0_path=/content/dam/caf/en
                    featuredParams.entrySet().removeIf(e -> e.getKey().matches(".*_path$"));

                    // Inject explicit featured paths as OR constraints
                    int i = 0;
                    for (String path : featuredPaths) {
                        featuredParams.put("99_group." + i + "_property", "jcr:path");
                        featuredParams.put("99_group." + i + "_property.value", path);
                        featuredParams.put("99_group." + i + "_property.operation", "equals");
                        i++;
                    }
                    featuredParams.put("99_group.p.or", "true");

                    // Build a fresh predicate group with the modified params
                    PredicateGroup featuredRoot = (querySearchPreProcessor != null)
                            ? querySearchPreProcessor.process(request, featuredParams)
                            : PredicateGroup.create(featuredParams);

                    Query featuredQuery = queryBuilder.createQuery(
                            featuredRoot,
                            resourceResolver.adaptTo(Session.class));

                    SearchResult featuredSearchResult = featuredQuery.getResult();

                    for (Hit hit : featuredSearchResult.getHits()) {
                        Resource hitResource = resourceResolver.getResource(hit.getPath());
                        if (hitResource != null) {
                            try {
                                // Use the same model factory logic as standard results
                                AssetResult assetSearchResult = modelFactory.getModelFromWrappedRequest(
                                        request, hitResource, AssetResult.class);
                                if (assetSearchResult != null) {
                                    featuredResults.add(assetSearchResult);
                                }
                            } catch (Exception e) {
                                logger.warn("Could not adapt featured hit at path {} to AssetResult", hit.getPath(), e);
                            }
                        }
                    }

                    // Re-order featuredResults to match author order in the tag multifield
                    if (!featuredPaths.isEmpty() && !featuredResults.isEmpty()) {

                        // 2.1 Build index: path -> order
                        Map<String, Integer> orderIdx = new HashMap<>(featuredPaths.size() * 2);
                        for (int iFeatured = 0; iFeatured < featuredPaths.size(); iFeatured++) {
                            orderIdx.put(normalizeAssetPath(featuredPaths.get(iFeatured)), iFeatured);
                        }

                        // 2.2 De-dup while preserving the first occurrence (rare but safe)
                        List<Result> dedup = new ArrayList<>(featuredResults.size());
                        Set<String> seen = new HashSet<>();
                        for (Result r : featuredResults) {
                            String p = normalizeAssetPath(r.getPath());
                            if (seen.add(p)) { // first time we see this asset
                                dedup.add(r);
                            }
                        }

                        // 2.3 Sort by the tag order; items not in the list fall to the end
                        dedup.sort(Comparator.comparingInt(r ->
                                orderIdx.getOrDefault(normalizeAssetPath(r.getPath()), Integer.MAX_VALUE)));

                        featuredResults.clear();
                        featuredResults.addAll(dedup);
                    }
                }

                String collectionName = request.getParameter(CAFConstants.COLLECTION_NAME);

                start = System.currentTimeMillis();
                CustomQueryBuilderResultsImpl resultsImpl = new CustomQueryBuilderResultsImpl(locale, results, searchResult, facets_enabled, isAssetsSearch, isPagesSearch, resultsBannerSrcUrl, resultsHeader, collectionName, user, cafSearchConfig, featuredResults);
                logger.debug("timer: CustomQueryBuilderResultsImpl completed in {} ms for {}", System.currentTimeMillis() - start, userId);

                if (resourceResolverLeakingReference != null)
                    resourceResolverLeakingReference.close();

                if (null != this.querySearchPostProcessor) {
                    return this.querySearchPostProcessor.process(request, query, resultsImpl, searchResult);
                } else {
                    return resultsImpl;
                }
            } catch (RepositoryException ignored) {
            }
        }

        return null;
    }

    private static String normalizeAssetPath(String path) {
        // Normalize anything like /content/dam/.../jcr:content/xxx back to the asset node
        if (path == null) return "";
        int idx = path.indexOf("/jcr:content");
        return (idx > 0) ? path.substring(0, idx) : path;
    }

    private IPFamily getIPFamilyInfo(Node node, String ipFamilyTagValue) throws RepositoryException {

        IPFamily ipFamily = null;

        if (null != node) {
            String showOnHomePagePropertyName = CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_SHOW_ON_HOMEPAGE;

            if (node.hasProperty(showOnHomePagePropertyName)) {
                Property showOnHomePageProperty = node.getProperty(showOnHomePagePropertyName);
                if (null != showOnHomePageProperty) {
                    if (Boolean.TRUE.equals(showOnHomePageProperty.getBoolean())) {

                        String ipFamilyPropertyName = CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_IPFAMILY;
                        if (node.hasProperty(ipFamilyPropertyName)) {
                            Property ipFamilyProperty = node.getProperty(ipFamilyPropertyName);
                            if (null != ipFamilyProperty) {
                                String parentIpFamilyTagValue;
                                if (ipFamilyProperty.isMultiple()) {
                                    parentIpFamilyTagValue = ipFamilyProperty.getValues()[0].getString();
                                }
                                else {
                                    parentIpFamilyTagValue = ipFamilyProperty.getString();
                                }

                                if (!StringUtils.isEmpty(parentIpFamilyTagValue) && parentIpFamilyTagValue.equals(ipFamilyTagValue)) {

                                    // confirm that there is no property value on this folder
                                    String propertyPropertyName = CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH + CAFConstants.CAF_PROPERTY_PROPERTY;
                                    if (!node.hasProperty(propertyPropertyName)) {

                                        ipFamily = new IPFamily();

                                        // get title, defaulting to node name in case there is no title
                                        String title = node.getName();
                                        if (node.hasProperty("jcr:content/jcr:title")) {
                                            title = node.getProperty("jcr:content/jcr:title").getString();
                                        } else if (node.hasProperty(JcrConstants.JCR_TITLE)) {
                                            title = node.getProperty(JcrConstants.JCR_TITLE).getString();
                                        }
                                        ipFamily.Title = title;

                                        ipFamily.Path = node.getPath().replaceAll(CAFConstants.CAF_DAM_ROOT + "/en/", "");
                                        ipFamily.Thumbnail = "/conf/caf/services/get-ipfamily-thumbnail?path=" + ipFamily.Path;
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (null == ipFamily && !node.getPath().equals(CAFConstants.CAF_DAM_ROOT)) {
                // recurse up the tree
                ipFamily = getIPFamilyInfo(node.getParent(), ipFamilyTagValue);
            }
        }

        return ipFamily;
    }

    private static class IPFamily implements Comparable<IPFamily> {
        private String Thumbnail = null;
        private String Title = null;
        private String Path = null;

        @Override
        public int compareTo(IPFamily ipFamily) {
            return this.Title.compareTo(ipFamily.Title);
        }
    }

    private Map<String, String> getParams(SlingHttpServletRequest request) {
        Map<String, String> params = new HashMap<>();
        RequestParameterMap rmap = request.getRequestParameterMap();

        // count the number of caf tags in the querystring
        int cafTagsCount = 0;
        String cafTagForBannerAndHeader = null;
        for (Map.Entry<String, RequestParameter[]> entry : (Iterable<Map.Entry<String, RequestParameter[]>>) request
                .getRequestParameterMap().entrySet()) {
            String key = entry.getKey();
            String value = ((RequestParameter[]) entry.getValue())[0].getString();

            if (key.endsWith("_values") && value.startsWith(CAFConstants.CAF_TAGS_ID_PREFIX)) {
                cafTagForBannerAndHeader = value;
                cafTagsCount++;
            }
        }

        if (cafTagsCount == 1) {
            // if just one caf tag, apply tag name to resultsHeader var used to display the header at the top of the results component
            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
                TagManager tm = serviceResourceResolver.adaptTo(TagManager.class);
                if (null != tm) {
                    Tag tag = tm.resolve(cafTagForBannerAndHeader);
                    if (null != tag) {

                        // get any associated banner url
                        Resource tagResource = serviceResourceResolver.getResource(tag.getPath());
                        if (null != tagResource) {
                            ValueMap valueMap = tagResource.getValueMap();
                            if (valueMap.containsKey(CAFConstants.CAF_PROPERTY_TAG_BANNER_IMAGE)) {
                                resultsBannerSrcUrl = valueMap.get(CAFConstants.CAF_PROPERTY_TAG_BANNER_IMAGE, String.class);
                            }
                        }

                        // get the title of the tag
                        resultsHeader = tag.getTitle(CAFUtils.getLocaleFromUri(request.getRequestURI()));
                    }
                }
            }
        } else {
            // if more or less than one caf tag, null out the value to ensure no header is shown
            if (StringUtils.isNotEmpty(resultsHeader)) {
                resultsHeader = null;
            }
        }

        // iterate again to apply extended business logic
        for (Map.Entry<String, RequestParameter[]> entry : (Iterable<Map.Entry<String, RequestParameter[]>>) request
                .getRequestParameterMap().entrySet()) {

            String key = entry.getKey();
            String value = ((RequestParameter[]) entry.getValue())[0].getString();

            // count querystring params. If just path, skip.
            boolean addPaths = true;
            if (cafSearchConfig.isIgnoreSearchPaths()) {
                if ((rmap.containsKey("fulltext") && rmap.containsKey("paths") && rmap.entrySet().size() > 1)
                        || request.getQueryString().contains("fulltext") && request.getQueryString().contains("paths")) {
                    addPaths = false;
                }
            }

            if (key.equals("paths")) {
                if (addPaths) {
                    try {
                        params.put(key, URLDecoder.decode(value, StandardCharsets.UTF_8.name()));
                    } catch (UnsupportedEncodingException e) {
                        e.printStackTrace();
                    }
                }
            } else {
                params.put(key, value);
            }
        }

        cleanParams(params);

        //forcefully add "and=true" 10_group.propertyvalues.and=true for studio selections
        String newKey = null;
        String newVal = null;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String val = entry.getValue();
            String key = entry.getKey();
            if (val.equals("./jcr:content/metadata/caf:studio") && key.endsWith("_group.propertyvalues.property")) {
                newKey = entry.getKey().replaceAll("propertyvalues.property", "propertyvalues.and");
                newVal = "true";
                break;
            }
        }
        if (null != newKey && null != newVal) {
            params.put(newKey, newVal);
        }

        CustomPagePredicate pagePredicate = request.adaptTo(CustomPagePredicate.class);
        PredicateGroup paramsPredicateGroup = PredicateConverter.createPredicates(params);

        CustomPagePredicate.ParamTypes[] excludeParamTypes = new CustomPagePredicate.ParamTypes[0];
        if (isPathsProvidedByRequestParams(pagePredicate, params))
            excludeParamTypes = new CustomPagePredicate.ParamTypes[]{CustomPagePredicate.ParamTypes.PATH};

        PredicateGroup combinedPredicateGroup = safeMerge(
                paramsPredicateGroup,
                pagePredicate.getPredicateGroup(excludeParamTypes));

        params = PredicateConverter.createMap(combinedPredicateGroup);

        return params;
    }

    private boolean isPathsProvidedByRequestParams(CustomPagePredicate pagePredicate,
                                                   Map<String, String> requestParams) {
        ValueMap pathPredicates = PredicateUtil.findPredicate(requestParams, AbstractPredicateServlet.PATH_PARAM, AbstractPredicateServlet.PATH_PARAM);
        if (pathPredicates.size() == 0)
            return false;
        List<String> allowedPaths = pagePredicate.getPaths();
        String[] allowedPathPrefixes = (String[]) pagePredicate.getPaths().stream()
                .map(path -> StringUtils.removeEnd(path, "/") + "/").toArray(x$0 -> new String[x$0]);
        boolean hasAllowed = false;
        for (String key : pathPredicates.keySet()) {
            String path = Text.makeCanonicalPath((String) pathPredicates.get(key, String.class));
            if (StringUtils.startsWithAny(path, (CharSequence[]) allowedPathPrefixes) || allowedPaths.contains(path)) {
                hasAllowed = true;
                continue;
            }
            requestParams.remove(key);
        }
        return hasAllowed;
    }

    private void cleanParams(Map<String, String> params) {
        //params.remove("p.guessTotal");
        params.remove("mode");
        params.remove("layout");
        params.remove("wcmmode");
        params.remove("forceeditcontext");
        params.remove("tag");
        params.remove(CAFConstants.QSTRING_TID);
    }

    private PredicateGroup safeMerge(final PredicateGroup src, final PredicateGroup dest) {
        final PredicateGroup merged = dest.clone();

        StreamSupport.stream(
                Spliterators.spliteratorUnknownSize(src.iterator(), Spliterator.ORDERED),
                false).forEach(predicate -> {

            if (!PredicateConverter.GROUP_PARAMETER_PREFIX.equals(predicate.getName()) &&
                    PredicateGroup.TYPE.equals(predicate.getType())) {
                // True = resets the predicate name, i.e. the group index.
                // Merge all other and remove their name's to allow QB to automatically group them
                merged.add(predicate.clone(true));
            } else {
                // If NOT a predicate group, OR is the 'p' predicate group, leave name alone.
                merged.add(predicate.clone(false));
            }
        });

        return merged;
    }

    private void debugPostQuery(SearchResult searchResult) {
        logger.debug("Executed query statement:\n{}", searchResult.getQueryStatement());
        logger.debug("Search results - Hits size [ {} ]", Integer.valueOf(searchResult.getHits().size()));
        logger.debug("Search results - Page count [ {} ]", Integer.valueOf(searchResult.getResultPages().size()));
        logger.debug("Search results - Page start index [ {} ]", Long.valueOf(searchResult.getStartIndex()));
        logger.debug("Search results - Running total [ {} ]",
                Long.valueOf(searchResult.getStartIndex() + searchResult.getHits().size()));
        logger.debug("Search results - Has more results [ {} ]", searchResult.hasMore());
        logger.debug("Search results - Total matches [ {} ]", Long.valueOf(searchResult.getTotalMatches()));
        logger.debug("Search results - Execution time in ms [ {} ]",
                Long.valueOf(searchResult.getExecutionTimeMillis()));
    }

    private void debugPostAdaptation(List<Result> results) {
        logger.trace("Adapted [ {} ] results to Result models", Integer.valueOf(results.size()));
    }

}

