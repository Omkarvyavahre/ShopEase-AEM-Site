package com.nbc.ubd.caf.core.jobs;

import com.day.cq.dam.api.Asset;
import com.day.cq.tagging.Tag;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.ModifiableValueMap;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

@Component(
        service = JobConsumer.class,
        immediate = true,
        name = "CAFUpdateAssetsByTagIdJobConsumer",
        property = {
                Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Update Assets as Featured by Tag ID Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_UPDATE_ASSETS_AS_FEATURED_FROM_TAGID
        }
)
public class UpdateAssetsAsFeaturedFromTag implements JobConsumer {

    private static final Logger logger = LoggerFactory.getLogger(UpdateAssetsAsFeaturedFromTag.class);

    @Override
    public JobResult process(Job job) {
        String changePath = job.getProperty("changePath", String.class);
        if (changePath == null) {
            logger.warn("No changePath provided to UpdateAssetsAsFeaturedFromTag, skipping");
            return JobResult.OK;
        }

        try (ResourceResolver resolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

            Resource tagRes = resolver.getResource(changePath);
            if (tagRes == null) {
                logger.warn("Tag resource not found at {}", changePath);
                return JobResult.OK;
            }

            Tag tag = tagRes.adaptTo(Tag.class);
            if (tag == null) {
                logger.warn("Resource at {} is not a Tag", changePath);
                return JobResult.OK;
            }

            String tagId = tag.getTagID();

            // Get featured assets directly from the tag multifield
            Set<String> newFeaturedAssets = new HashSet<>(Arrays.asList(
                    Optional.ofNullable(tagRes.getValueMap()
                                    .get(CAFConstants.CAF_PROPERTY_TAG_FEATURED_ASSETS, String[].class))
                            .orElse(new String[0])
            ));

            logger.info("Tag {} currently has {} featured assets", tagId, newFeaturedAssets.size());

            // Query for assets that already have this tag in metadata
            Iterator<Resource> existingAssets = resolver.findResources(
                    "SELECT * FROM [dam:Asset] AS asset " +
                            "WHERE asset.[jcr:content/metadata/" + CAFConstants.CAF_PROPERTY_FEATURED_FOR_TAGS + "] = '" + tagId + "'",
                    "JCR-SQL2");

            Set<String> processedAssets = new HashSet<>();

            while (existingAssets.hasNext()) {
                Resource assetRes = existingAssets.next();
                String assetPath = assetRes.getPath();
                processedAssets.add(assetPath);

                Resource metadata = assetRes.getChild(CAFConstants.JCR_CONTENT_METADATA);
                if (metadata == null) {
                    continue;
                }

                ModifiableValueMap mvm = metadata.adaptTo(ModifiableValueMap.class);
                if (mvm == null) {
                    continue;
                }

                Set<String> tags = new HashSet<>(Arrays.asList(
                        Optional.ofNullable(mvm.get(CAFConstants.CAF_PROPERTY_FEATURED_FOR_TAGS, String[].class))
                                .orElse(new String[0])
                ));

                // If asset is no longer in the tag multifield, remove the tagId
                if (!newFeaturedAssets.contains(assetPath) && tags.remove(tagId)) {
                    mvm.put(CAFConstants.CAF_PROPERTY_FEATURED_FOR_TAGS, tags.toArray(new String[0]));
                    logger.debug("Removed featured tag {} from asset {}", tagId, assetPath);
                }
            }

            // Add tagId to new assets not yet processed
            for (String assetPath : newFeaturedAssets) {
                if (processedAssets.contains(assetPath)) {
                    continue; // already checked
                }

                Resource assetRes = resolver.getResource(assetPath);
                if (assetRes == null) {
                    logger.warn("Featured asset not found at {}", assetPath);
                    continue;
                }

                Asset asset = assetRes.adaptTo(Asset.class);
                if (asset == null) {
                    logger.warn("Resource at {} is not an Asset", assetPath);
                    continue;
                }

                Resource metadata = assetRes.getChild(CAFConstants.JCR_CONTENT_METADATA);
                if (metadata == null) {
                    continue;
                }

                ModifiableValueMap mvm = metadata.adaptTo(ModifiableValueMap.class);
                if (mvm == null) {
                    continue;
                }

                Set<String> tags = new HashSet<>(Arrays.asList(
                        Optional.ofNullable(mvm.get(CAFConstants.CAF_PROPERTY_FEATURED_FOR_TAGS, String[].class))
                                .orElse(new String[0])
                ));

                if (tags.add(tagId)) {
                    mvm.put(CAFConstants.CAF_PROPERTY_FEATURED_FOR_TAGS, tags.toArray(new String[0]));
                    logger.debug("Added featured tag {} to asset {}", tagId, assetPath);
                }
            }

            // Commit all changes in one go
            resolver.commit();

        } catch (Exception e) {
            logger.error("Error processing UpdateAssetsAsFeaturedFromTag for {}", changePath, e);
            return JobResult.FAILED;
        }

        return JobResult.OK;
    }
}
