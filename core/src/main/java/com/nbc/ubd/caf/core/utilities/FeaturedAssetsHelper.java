package com.nbc.ubd.caf.core.utilities;

import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;

public class FeaturedAssetsHelper {
    public static List<String> getFeaturedPathsByTID(String tid, ResourceResolver serviceResourceResolver, Logger logger) {
        List<String> assetPaths = new ArrayList<>();
        if (StringUtils.isNotEmpty(tid) && tid.startsWith(CAFConstants.CAF_TAGS_ID_PREFIX)) {
            TagManager tm = serviceResourceResolver.adaptTo(TagManager.class);
            if (tm != null) {
                Tag tag = tm.resolve(tid);
                if (tag != null) {
                    Resource tagResource = serviceResourceResolver.getResource(tag.getPath());
                    if (tagResource != null) {
                        getTagValueMap(logger, assetPaths, tagResource);
                    }
                }
            }
        }
        return assetPaths;
    }

    public static List<String> getFeaturedPathsFromQueryString(String queryString, ResourceResolver serviceResourceResolver, Logger logger) {
        List<String> assetPaths = new ArrayList<>();

        if (StringUtils.isBlank(queryString)) {
            logger.debug("Query string is blank; returning empty list.");
            return assetPaths;
        }

        // Match all caf-tags:* values in the query string (URL-decoded or encoded)
        Pattern tagPattern = Pattern.compile("(caf-tags:[^&%]+)");
        Matcher matcher = tagPattern.matcher(URLDecoder.decode(queryString, StandardCharsets.UTF_8));

        Set<String> tagIds = new LinkedHashSet<>(); // maintain order and avoid duplicates
        while (matcher.find()) {
            String tagId = matcher.group(1).trim();
            tagIds.add(tagId);
        }

        if (tagIds.isEmpty()) {
            logger.debug("No caf-tags found in query string.");
            return assetPaths;
        }

        TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
        if (tagManager == null) {
            logger.warn("TagManager could not be adapted from resolver.");
            return assetPaths;
        }

        for (String tagId : tagIds) {
            if (!tagId.startsWith(CAFConstants.CAF_TAGS_ID_PREFIX)) {
                continue;
            }

            try {
                Tag tag = tagManager.resolve(tagId);
                if (tag == null) {
                    logger.debug("Tag not found for id: {}", tagId);
                    continue;
                }

                Resource tagResource = serviceResourceResolver.getResource(tag.getPath());
                if (tagResource == null) {
                    continue;
                }

                getTagValueMap(logger, assetPaths, tagResource);
            } catch (Exception e) {
                logger.error("Error processing tag {}: {}", tagId, e.getMessage(), e);
            }
        }

        return assetPaths;
    }

    private static void getTagValueMap(Logger logger, List<String> assetPaths, Resource tagResource) {
        ValueMap vm = tagResource.getValueMap();
        if (vm.containsKey(CAFConstants.CAF_PROPERTY_TAG_FEATURED_ASSETS)) {
            Object rawValue = vm.get(CAFConstants.CAF_PROPERTY_TAG_FEATURED_ASSETS);

            if (rawValue instanceof String) {
                assetPaths.add((String) rawValue);
            } else if (rawValue instanceof String[]) {
                assetPaths.addAll(Arrays.asList((String[]) rawValue));
            } else {
                logger.warn("Unexpected type for {}: {}", CAFConstants.CAF_PROPERTY_TAG_FEATURED_ASSETS, rawValue.getClass());
            }
        }
    }

}
