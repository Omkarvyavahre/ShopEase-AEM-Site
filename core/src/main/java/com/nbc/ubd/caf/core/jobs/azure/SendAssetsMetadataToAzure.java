package com.nbc.ubd.caf.core.jobs.azure;

import com.day.cq.search.PredicateGroup;
import com.day.cq.search.Query;
import com.day.cq.search.QueryBuilder;
import com.day.cq.search.result.Hit;
import com.day.cq.search.result.SearchResult;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.bind.DatatypeConverter;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.*;

@Component(service = JobConsumer.class,
        immediate = true,
        name = "CAF_Asset_Metadata_Export_Job",
        property = {
                Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Export Asset Metadata Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_UPDATE_ASSETS_METADATA_IN_AZURE
        })
public class SendAssetsMetadataToAzure implements JobConsumer {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient QueryBuilder queryBuilder;

    private static final int BATCH_SIZE = 1000; // adjust as needed
    private static final List<String> METADATA_FIELDS = Arrays.asList(
            "caf:admin-notes", "caf:assetState", "caf:assetcategory", "caf:assettype", "caf:category",
            "caf:character", "caf:contentengine", "caf:disclaimer", "caf:embargo-end", "caf:embargo-end-pod",
            "caf:events", "caf:eventtype", "caf:hotel", "caf:ip-family", "caf:keywords", "caf:notes",
            "caf:on-shelf-year", "caf:park", "caf:property", "caf:regions", "caf:regions-countries",
            "caf:related-guide", "caf:restrictions", "caf:rights-download-allowed", "caf:rights-download-not-allowed",
            "caf:rights-watermark-notrequired", "caf:rights-watermark-required", "caf:rsg-property-ids",
            "caf:season-type", "caf:studio", "caf:talent", "caf:watermark-formatting-font-style",
            "caf:watermark-formatting-style", "caf:watermark-formatting-text", "caf:watermark-formatting-weight",
            "caf:watermark-imagelevel", "caf:watermark-imagelevel-filetypes", "caf:watermark-imagelevel-pagenumbers",
            "caf:watermark-pagelevel", "caf:watermark-pagelevel-pagenumbers", "caf:year", "dam:sha1",
            "dam:size", "dc:format", "dc:title"
    );

    @Override
    public JobResult process(Job job) {
        if (runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {
            return JobResult.CANCEL;
        }

        if (!azureFunctionsConfig.isAzure_upload_assets_metadata_enabled()) {
            logger.warn("Azure upload assets metadata is not enabled via CM var. Skipping job {}", job.getId());
            return JobResult.CANCEL;
        }

        logger.debug("Starting job {}", job.getId());

        try (ResourceResolver serviceResourceResolver =
                     CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

            String modifiedSince = (String) job.getProperty("modifiedSince");

            List<Map<String, Object>> assets = collectAssets(serviceResourceResolver, modifiedSince);

            Map<String, Object> exportMap = new HashMap<>();
            exportMap.put("timestamp", Instant.now().toString());
            exportMap.put("assets", assets);

            String uri = azureFunctionsConfig.getAzure_upload_assets_metadata_uri();
            CAFUtils.sendJsonAsFileToAzureFunction(exportMap, "aem_assets_metadata.json.gz", uri, azureFunctionsConfig);
        }

        return JobResult.OK;
    }

    private List<Map<String, Object>> collectAssets(ResourceResolver resolver, String modifiedSince) {
        List<Map<String, Object>> assets = new ArrayList<>();

        Calendar lowerBound = null;
        if (modifiedSince != null && !modifiedSince.isEmpty()) {
            lowerBound = DatatypeConverter.parseDateTime(modifiedSince);
        }

        int start = 0;
        boolean hasMore = true;
        int batchCount = 0;
        long totalStartTime = System.currentTimeMillis();

        while (hasMore) {
            Map<String, String> map = new HashMap<>();
            map.put("path", "/content/dam/caf/en");
            map.put("type", "dam:Asset");
            map.put("p.limit", String.valueOf(BATCH_SIZE));
            map.put("p.offset", String.valueOf(start));
            map.put("p.guessTotal", "true");
            map.put("orderby", "@jcr:content/metadata/jcr:lastModified");
            map.put("orderby.sort", "asc");

            if (lowerBound != null) {
                String isoDate = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
                        .format(lowerBound.getTime());
                map.put("daterange.property", "@jcr:content/metadata/jcr:lastModified");
                map.put("daterange.lowerBound", isoDate);
            }

            batchCount++;
            long batchStartTime = System.currentTimeMillis();

            Query query = queryBuilder.createQuery(PredicateGroup.create(map),
                    resolver.adaptTo(javax.jcr.Session.class));
            SearchResult result = query.getResult();
            List<Hit> hits = result.getHits();

            long batchDuration = System.currentTimeMillis() - batchStartTime;
            logger.debug("Executed asset metadata query batch {} (offset {}): {} results returned in {} ms",
                    batchCount, start, hits.size(), batchDuration);

            if (hits.isEmpty()) {
                hasMore = false;
                continue;
            }

            for (Hit hit : hits) {
                try {
                    Resource metadataRes = hit.getResource().getChild("jcr:content/metadata");
                    if (metadataRes != null) {
                        Map<String, Object> assetMap = collectMetadata(metadataRes);
                        assets.add(assetMap);
                    }
                } catch (Exception e) {
                    logger.error("Error processing hit {}", hit, e);
                }
            }

            start += BATCH_SIZE;
            hasMore = hits.size() == BATCH_SIZE; // stop if fewer than batch size
        }

        long totalDuration = System.currentTimeMillis() - totalStartTime;
        logger.debug("Finished collecting assets. Total assets processed: {} in {} ms across {} batches",
                assets.size(), totalDuration, batchCount);

        return assets;
    }

    private Map<String, Object> collectMetadata(Resource metadataRes) {
        Map<String, Object> map = new HashMap<>();
        ValueMap vm = metadataRes.adaptTo(ValueMap.class);

        String assetPath = metadataRes.getParent().getParent().getPath();
        map.put("assetPath", assetPath);
        map.put("filename", metadataRes.getParent().getParent().getName());

        Calendar lastModified = vm.get("jcr:lastModified", Calendar.class);
        if (lastModified != null) {
            map.put("lastModified", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX")
                    .format(lastModified.getTime()));
        }
        map.put("ingestTimestamp", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX")
                .format(new Date()));

        for (String field : METADATA_FIELDS) {
            Object val = vm.get(field);

            if (val != null) {
                if (val instanceof String[]) {
                    map.put(field, Arrays.asList((String[]) val));
                } else if (val instanceof Calendar) {
                    map.put(field, new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX")
                            .format(((Calendar) val).getTime()));
                } else if (val instanceof Date) {
                    map.put(field, new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX")
                            .format((Date) val));
                } else if (val instanceof Long[]) {
                    map.put(field, Arrays.asList((Long[]) val));
                } else if (val instanceof Number || val instanceof Boolean) {
                    map.put(field, val);
                } else {
                    map.put(field, val.toString());
                }
            } else {
                map.put(field, null);
            }
        }

        return map;
    }
}
