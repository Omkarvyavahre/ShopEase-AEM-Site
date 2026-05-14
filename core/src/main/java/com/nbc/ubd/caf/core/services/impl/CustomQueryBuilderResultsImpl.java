package com.nbc.ubd.caf.core.services.impl;

import com.adobe.aem.commons.assetshare.search.results.Result;
import com.adobe.aem.commons.assetshare.search.results.Results;
import com.day.cq.search.eval.JcrPropertyPredicateEvaluator;
import com.day.cq.search.facets.Bucket;
import com.day.cq.search.facets.Facet;
import com.day.cq.search.result.Hit;
import com.day.cq.search.result.SearchResult;
import com.day.cq.tagging.TagManager;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.CAFSearchConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.WatermarkInfo;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.JcrConstants;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import java.util.*;

public class CustomQueryBuilderResultsImpl extends CustomAbstractResultsImpl implements Results {

    private final SearchResult searchResult;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    private static Map<String, Facet> facets = null;

    private static JsonObject extendedMetadataRequest = null;

    public CustomQueryBuilderResultsImpl(Locale locale,
                                         List<Result> results,
                                         SearchResult searchResult,
                                         boolean facets_enabled,
                                         boolean isAssetsSearch,
                                         boolean isPagesSearch,
                                         String resultsBannerSrcUrl,
                                         String resultsHeader,
                                         String collectionName,
                                         User user,
                                         CAFSearchConfig cafSearchConfig,
                                         List<Result> featuredResults) throws RepositoryException {

        String userId = user.getID();
        logger.trace("CAF FILTERS: **** Entering CustomQueryBuilderResultsImpl() **** ");

        long startTime = System.currentTimeMillis();

        this.userId = userId;

        this.results = Collections.unmodifiableList(results);
        this.size = this.results.size();
        this.searchResult = searchResult;
        this.timeTaken = searchResult.getExecutionTimeMillis();
        this.nextOffset = (searchResult.getNextPage() != null)
                ? searchResult.getNextPage().getStart()
                : -1L;
        this.runningTotal = searchResult.getStartIndex() + searchResult.getHits().size();
        this.moreThanTotal = searchResult.hasMore();
        this.status = Results.Status.SUCCESS;

        this.setInThisCollection(StringUtils.isNotEmpty(collectionName));
        this.resultsBannerSrcUrl = resultsBannerSrcUrl;
        this.resultsHeader = resultsHeader;

        this.total = searchResult.getTotalMatches();
        this.more = (searchResult.hasMore() || this.runningTotal < this.total);

        this.featuredResults = featuredResults;

        // set watermarking status and restrictions for BOTH normal and featured results
        try (ResourceResolver serviceResourceResolver =
                     CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

            UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);

            // get all restrictions tags
            TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
            assert tagManager != null;
            String restrictionsParentPath = CAFConstants.CAF_TAGS_ROOT + "/restrictions";
            HashMap<String, String> restrictionsTagsMap =
                    CAFUtils.getChildTags(restrictionsParentPath, tagManager, locale);

            // combine both sets of assets
            List<String> allAssetPaths = new ArrayList<>();
            for (Hit hit : searchResult.getHits()) {
                allAssetPaths.add(hit.getPath());
            }
            if (null != featuredResults && !featuredResults.isEmpty()) {
                for (Result r : featuredResults) {
                    allAssetPaths.add(r.getPath());
                }
            }

            // check download rights
            if (cafSearchConfig.isDo_download_access_check()) {
                List<String> allowedDownloadPaths =
                        CAFUtils.validateAccessToDownloadMultipleAssets(allAssetPaths, user,
                                serviceUserManager, serviceResourceResolver);
                for (String assetPath : allAssetPaths) {
                    if (!allowedDownloadPaths.isEmpty()) {
                        this.canDownloadMap.put(assetPath, allowedDownloadPaths.contains(assetPath));
                    } else {
                        this.canDownloadMap.put(assetPath, Boolean.TRUE);
                    }
                }
            } else {
                for (String assetPath : allAssetPaths) {
                    this.canDownloadMap.put(assetPath, Boolean.TRUE);
                }
            }

            // check watermarking info
            if (cafSearchConfig.isDo_watermark_check()) {
                List<WatermarkInfo> watermarkInfos =
                        CAFUtils.Watermarking.getWatermarkingAndRestrictionsInfoInBatch(allAssetPaths,
                                user, serviceUserManager, serviceResourceResolver);
                if (!watermarkInfos.isEmpty()) {
                    for (WatermarkInfo watermarkInfo : watermarkInfos) {
                        String path = watermarkInfo.getAssetPath();

                        this.watermarkRequiredMap.put(path, watermarkInfo.isWatermarkRequired());

                        String restrictions = watermarkInfo.getRestrictions();
                        if (StringUtils.isNotEmpty(restrictions)) {
                            String restrictionsConcat = "";
                            String[] restrictionTagIds = restrictions
                                    .replaceAll("\"", "")
                                    .replaceAll(CAFConstants.STRING_DELIMITER_LEVEL_1, ",")
                                    .split(",");
                            List<String> restrictionsList = new ArrayList<>();
                            for (String restrictionTagId : restrictionTagIds) {
                                if (StringUtils.isNotEmpty(restrictionTagId)) {
                                    String restriction =
                                            restrictionsTagsMap.getOrDefault(restrictionTagId, StringUtils.EMPTY);
                                    restrictionsList.add(restriction);

                                    if (StringUtils.isNotEmpty(restrictionsConcat)) {
                                        restrictionsConcat += ", ";
                                    }
                                    restrictionsConcat += restriction;
                                }
                            }

                            if (!restrictionsList.isEmpty()) {
                                this.restrictionsMap.put(path,
                                        restrictionsList.toArray(new String[0]));
                                this.restrictionsConcatMap.put(path, restrictionsConcat);
                            }
                        }
                    }
                }
            }

            // get html for page results
            if (isPagesSearch) {
                for (String assetPath : allAssetPaths) {
                    Resource resource =
                            serviceResourceResolver.getResource(assetPath + "/jcr:content/root/responsivegrid/text");
                    if (null != resource) {
                        String text = resource.getValueMap().get("text", String.class);
                        this.htmlMap.put(assetPath, text);
                    }
                }
            }
        }

        // overrides for folder level search counts
        if (!isAssetsSearch) {
            this.runningTotal = this.size;
            this.total = this.size;
        }

        // only extract facets if the returned number of results is below the defined threshold
        if (facets_enabled && this.total > 0) {
            facets = searchResult.getFacets();
            if (facets != null) {
                for (Map.Entry<String, Facet> entry : facets.entrySet()) {
                    if (!entry.getKey().contains("mainasset") && !entry.getKey().equals("type")) {
                        Facet facet = entry.getValue();
                        if (facet.getContainsHit()) {
                            for (Bucket bucket : facet.getBuckets()) {
                                String name = bucket.getPredicate()
                                        .get(JcrPropertyPredicateEvaluator.PROPERTY, "")
                                        .replaceAll(CAFConstants.JCR_CONTENT_METADATA + CAFConstants.BACKSLASH, "")
                                        .replaceAll(JcrConstants.JCR_CONTENT + CAFConstants.BACKSLASH, "");
                                String key = bucket.getValue();
                                long count = bucket.getCount();
                                this.facetsMap.put(name + "|" + key, count);
                            }
                        }
                    }
                }
            }
        }

        logger.trace("CAF FILTERS: **** End of CustomQueryBuilderResultsImpl() **** ");
    }

    final SearchResult getSearchResult() {
        return this.searchResult;
    }

    public ValueMap getAdditionalData() {
        return this.additionalData;
    }

    public Map<String, Long> getFacetsMap() {
        return this.facetsMap;
    }
}
