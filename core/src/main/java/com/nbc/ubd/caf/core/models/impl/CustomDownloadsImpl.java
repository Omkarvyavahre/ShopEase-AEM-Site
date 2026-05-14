package com.nbc.ubd.caf.core.models.impl;

import com.adobe.aem.commons.assetshare.components.actions.ActionHelper;
import com.adobe.aem.commons.assetshare.configuration.AssetDetailsResolver;
import com.adobe.aem.commons.assetshare.configuration.Config;
import com.adobe.aem.commons.assetshare.content.AssetModel;
import com.adobe.cq.dam.download.api.DownloadException;
import com.adobe.cq.dam.download.api.DownloadProgress;
import com.adobe.cq.dam.download.api.DownloadService;
import com.adobe.cq.export.json.ComponentExporter;
import com.adobe.cq.export.json.ExporterConstants;
import com.day.cq.commons.Externalizer;
import com.day.cq.dam.api.Asset;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.ascextensions.CustomDownloadEntry;
import com.nbc.ubd.caf.core.ascextensions.CustomPlaceholderDownloadEntry;
import com.nbc.ubd.caf.core.ascextensions.impl.CustomDownloadEntryImpl;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RequestDownloadServletConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.models.CustomDownloads;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadItemModel;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadRequestModel;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadRequestZipFileModel;
import com.nbc.ubd.caf.core.pojos.AzureUserDownloadsList.AzureUserDownloadsListModel;
import com.nbc.ubd.caf.core.pojos.DownloadAssetAndMetadata;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.models.annotations.Default;
import org.apache.sling.models.annotations.Exporter;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;
import org.apache.sling.models.factory.ModelFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nonnull;
import javax.inject.Inject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

@Model(
        adaptables = { SlingHttpServletRequest.class },
        adapters = { CustomDownloads.class },
        resourceType = CustomDownloadsImpl.RESOURCE_TYPE
)
@Exporter(name = ExporterConstants.SLING_MODEL_EXPORTER_NAME, extensions = ExporterConstants.SLING_MODEL_EXTENSION)
public class CustomDownloadsImpl implements CustomDownloads, ComponentExporter {

    private static final Logger log = LoggerFactory.getLogger(CustomDownloadsImpl.class);

    static final String RESOURCE_TYPE = "caf/components/asset-share-commons/modals/downloads";
    private static final String REQ_PARAM_DOWNLOAD_IDS = "downloadId";

    @Self
    @Required
    private SlingHttpServletRequest request;

    @SlingObject
    @Required
    private ResourceResolver resourceResolver;

    @OSGiService
    private ActionHelper actionHelper;

    @OSGiService
    private DownloadService downloadService;

    @Inject
    @Required
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Inject
    @Required
    private transient RunModesConfig runModesConfig;

    @Inject
    @Required
    private transient ModelFactory modelFactory;

    @Inject
    @Required
    private transient AssetDetailsResolver assetDetailsResolver;

    @Inject
    @Required
    private transient RequestDownloadServletConfig requestDownloadServletConfig;

    @Inject
    @Required
    private transient Externalizer externalizer;

    @ValueMapValue
    @Default(booleanValues = false)
    private Boolean isAdmin;

    @ValueMapValue
    @Default(booleanValues = false)
    private Boolean aemDownloads;

    @ValueMapValue
    @Default(booleanValues = false)
    private Boolean azureDownloads;

    private List<CustomDownloadEntry> activeDownloads = null;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public List<CustomDownloadEntry> getDownloads() throws DownloadException {

        // ensure no admin mode on publish
        if (runModesConfig.getRunModes().contains(CAFConstants.PUBLISH) && isAdmin) {
            isAdmin = false;
        }

        if (activeDownloads == null) {
            activeDownloads = new ArrayList<>();


            /*
            final List allowedDownloadIds = getAllowedDownloadIds(request);
            final Calendar now = Calendar.getInstance();

                activeDownloads = StreamSupport.stream(downloadService.getDownloadIds(resourceResolver).spliterator(), false)
                        .filter(id -> allowedDownloadIds.contains(id))
                        .map(id -> {
                            try {
                                final DownloadProgress downloadProgress = downloadService.getProgress(id, resourceResolver);
                                if (downloadProgress != null) {
                                    return new CustomDownloadEntryImpl(request, id, downloadProgress);
                                } else {
                                    return null;
                                }
                            } catch (DownloadException e) {
                                if (log.isWarnEnabled()) {
                                    log.warn("Unable to get async DownloadProgress for downloadId [ {} ] for user [ {} ]", id, resourceResolver.getUserID(), e);
                                }
                                return null;
                            }
                        })
                        .filter(Objects::nonNull)
                        .filter((downloadEntry) -> {
                            // Filter out any Download Progress that is older than 1 hour
                            if (downloadEntry.getFinished() == null) {
                                return true;
                            } else {
                                return Duration.between(downloadEntry.getFinished().toInstant(), now.toInstant()).abs().toHours() <= 1;
                            }
                        })
                        .collect(Collectors.toList());

            if (StringUtils.isBlank(request.getRequestPathInfo().getSelectorString()) &&
                    (WCMMode.EDIT.equals(WCMMode.fromRequest(request)) || WCMMode.PREVIEW.equals(WCMMode.fromRequest(request)))) {
                // Only show this in AEM Author edit or preview mode when loaded on the Action page itself (vs. XHR'ing the list in via the .partial selector)
                activeDownloads.add(new CustomPlaceholderDownloadEntry(request, "01-02", DownloadProgress.Status.PROCESSING, 2, "/", "/"));
                activeDownloads.add(new CustomPlaceholderDownloadEntry(request, "02-03", DownloadProgress.Status.SUCCESSFUL, 3, "/", "/"));
                activeDownloads.add(new CustomPlaceholderDownloadEntry(request, "04-05", DownloadProgress.Status.PARTIALLY_SUCCESSFUL, 4, "/", "/"));
                activeDownloads.add(new CustomPlaceholderDownloadEntry(request, "06-07", DownloadProgress.Status.FAILED, 2, "", "/"));
            }*/

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    .withZone(ZoneOffset.UTC);

            // get azure downloads data, which includes aem-only downloads
            AzureUserDownloadsListModel azureUserDownloadsListModel = getAzureDownloadsListModel(isAdmin ? null : request.getResourceResolver().getUserID(), request);
            if (null != azureUserDownloadsListModel && null != azureUserDownloadsListModel.getDownloads()) {
                for (AzureDownloadRequestModel downloadRequest : azureUserDownloadsListModel.getDownloads()) {

                    String strStartTime = "";
                    String strEndTime = "";
                    
                    String detailsPageUrl = null;

                    // get data for aem-only downloads from aem downloads service
                    if (downloadRequest.isSkipWatermarking()
                            && StringUtils.isNotEmpty(downloadRequest.getAemRequestId())
                            && null != downloadRequest.getZipFileInfo()) {

                        if (aemDownloads) {
                            DownloadProgress downloadProgress = null;
                            String aemRequestId = downloadRequest.getAemRequestId();
                            if (StringUtils.isNotEmpty(aemRequestId)) {
                                try {
                                    downloadProgress = downloadService.getProgress(downloadRequest.getAemRequestId(), resourceResolver);
                                } catch (DownloadException e) {
                                    logger.warn("cannot get download progress from AEM downloads service with AEM id {} | {}", aemRequestId, e.getMessage());
                                }
                            }

                            if (null != downloadProgress) {
                                JsonObject metadata;
                                CustomDownloadEntryImpl ce = new CustomDownloadEntryImpl(request, downloadRequest.getAemRequestId(), downloadProgress);

                                JsonArray metadataItems = new JsonArray();
                                List<String> successes = new ArrayList<>();
                                for (String success : ce.getSuccesses()) {

                                    Asset asset = null;
                                    DownloadAssetAndMetadata downloadAssetAndMetadata = getDetailsPageUrlFromName(success, downloadRequest);
                                    if (null != downloadAssetAndMetadata) {
                                        detailsPageUrl = downloadAssetAndMetadata.getDetailsPageUrl();
                                        asset = downloadAssetAndMetadata.getAsset();
                                    }

                                    detailsPageUrl = StringUtils.isEmpty(detailsPageUrl) ? "#" : detailsPageUrl;
                                    successes.add("<a class=\"download-details-link\" href=\"" + detailsPageUrl + "\">" + success + "</a>");

                                    metadata = CAFUtils.getPrimaryAssetMetadata(asset);
                                    metadataItems.add(metadata);
                                }

                                List<String> failures = new ArrayList<>(ce.getFailures());

                                CustomPlaceholderDownloadEntry entry = new CustomPlaceholderDownloadEntry(
                                        request,
                                        downloadRequest.getUser().getUid(),
                                        downloadRequest.getUser().getEmail(),
                                        downloadRequest.getUser().getName(),
                                        ce.getName(),
                                        downloadRequest.getId(),
                                        downloadRequest.getAemRequestId(),
                                        ce.getStatus(),
                                        ce.getTotalCount(),
                                        ce.getURI(),
                                        null,
                                        detailsPageUrl,
                                        CAFConstants.CAF_PLACEHOLDER_IMAGE_FOLDER_THUMBNAILS,
                                        false,
                                        true,
                                        false,
                                        false,
                                        strStartTime,
                                        strEndTime,
                                        metadataItems);

                                entry.setArchive(true);

                                Collections.sort(successes);
                                Collections.sort(failures);

                                entry.setSuccesses(successes);
                                entry.setFailures(failures);

                                entry.setNumSuccesses(successes.size());

                                entry.setFileSizeInBytes(ce.getTotalSize());

                                activeDownloads.add(entry);
                            }

                        }
                    } else {
                        boolean showRetry = false;
                        DownloadProgress.Status status = DownloadProgress.Status.PROCESSING;

                        // Azure downloads (downloads with any watermarked assets)
                        if (StringUtils.isNotEmpty(downloadRequest.getStartTime())) {

                            Instant inStartTime = Instant.parse(downloadRequest.getStartTime());

                            if (inStartTime
                                    .isAfter(Instant.now()
                                            .minus(Duration.ofDays(requestDownloadServletConfig.getNumber_of_days_for_downloads_history())))) {

                                strStartTime = formatter.format(inStartTime);

                                if (StringUtils.isNotEmpty(downloadRequest.getEndTime())) {
                                    Instant inEndTime = Instant.parse(downloadRequest.getEndTime());
                                    if (!inEndTime.equals(Instant.EPOCH)) {
                                        strEndTime = formatter.format(inEndTime);
                                    }
                                }

                                String url = null;
                                List<String> successes = new ArrayList<>();
                                List<String> failures = new ArrayList<>();

                                Collection<AzureDownloadItemModel> items = downloadRequest.getAssetDownloadItems();

                                if (null != downloadRequest.getZipFileInfo()) {
                                    // zipped files
                                    AzureDownloadRequestZipFileModel zipInfo = downloadRequest.getZipFileInfo();

                                    boolean _zipHasWatermarking = false;
                                    boolean addToTable = true;
                                    // determine if any items have watermarking needed set as true
                                    for (AzureDownloadItemModel item : items) {
                                        if (item.isWatermarkNeeded()) {
                                            _zipHasWatermarking = true;
                                            break;
                                        }
                                    }

                                    if (_zipHasWatermarking) {
                                        if (aemDownloads && !azureDownloads) {
                                            addToTable = false;
                                        }
                                    } else {
                                        if (!aemDownloads && azureDownloads) {
                                            addToTable = false;
                                        }
                                    }

                                    if (addToTable) {
                                        url = (StringUtils.isEmpty(zipInfo.getSasUrl()) ? url : zipInfo.getSasUrl());

                                        JsonArray metadataItems = new JsonArray();
                                        boolean isWatermarked = false;

                                        for (AzureDownloadItemModel item : items) {
                                            JsonObject metadata;

                                            Asset asset = null;
                                            DownloadAssetAndMetadata downloadAssetAndMetadata = getDetailsPageUrl(item.getPath());
                                            if (null != downloadAssetAndMetadata) {
                                                detailsPageUrl = downloadAssetAndMetadata.getDetailsPageUrl();
                                                asset = downloadAssetAndMetadata.getAsset();
                                            }

                                            detailsPageUrl = StringUtils.isEmpty(detailsPageUrl) ? "#" : detailsPageUrl;

                                            String successText = item.getFileName();
                                            successText = "<a class=\"download-details-link\" href=\"" + detailsPageUrl + "\">" + successText + "</a>";

                                            successes.add(successText);
                                            if (!isWatermarked && item.isWatermarkNeeded()) {
                                                isWatermarked = true;
                                            }

                                            metadata = CAFUtils.getPrimaryAssetMetadata(asset);
                                            metadataItems.add(metadata);
                                        }

                                        // if iswatermarked and there is a sasurl that is valid, add that url
                                        // if it is not watermarked, show the download with no url
                                        // if there is a sasurl that is not valid, show without a url
                                        boolean showDownload = false;

                                        if (isWatermarked) {
                                            showDownload = true;
                                            if (StringUtils.isEmpty(url) || !CAFUtils.CheckExternalURL(url)) {
                                                url = null;
                                            }
                                        }

                                        status = getStatus(downloadRequest.getStatus());
                                        showRetry = getShowRetry(status, inStartTime);

                                        CustomPlaceholderDownloadEntry entry = new CustomPlaceholderDownloadEntry(
                                                request,
                                                downloadRequest.getUser().getUid(),
                                                downloadRequest.getUser().getEmail(),
                                                downloadRequest.getUser().getName(),
                                                zipInfo.getBlobPath(),
                                                downloadRequest.getId(),
                                                downloadRequest.getAemRequestId(),
                                                status,
                                                zipInfo.getNumberOfFiles(),
                                                url,
                                                null,
                                                detailsPageUrl,
                                                CAFConstants.CAF_PLACEHOLDER_IMAGE_FOLDER_THUMBNAILS,
                                                isWatermarked,
                                                showDownload,
                                                showRetry,
                                                false,
                                                strStartTime,
                                                strEndTime,
                                                metadataItems);

                                        entry.setArchive(true);

                                        Collections.sort(successes);
                                        Collections.sort(failures);

                                        entry.setSuccesses(successes);
                                        entry.setFailures(failures);

                                        entry.setNumSuccesses(successes.size());

                                        entry.setFileSizeInBytes(zipInfo.getZipFileFileSize());

                                        activeDownloads.add(entry);
                                    }

                                } else {
                                    // non-zipped files
                                    JsonArray metadataItems = new JsonArray();

                                    for (AzureDownloadItemModel item : items) {

                                        if (item.isWatermarkNeeded()) {
                                            if (aemDownloads && !azureDownloads) {
                                                continue;
                                            }
                                        } else {
                                            if (!aemDownloads && azureDownloads) {
                                                continue;
                                            }
                                        }

                                        JsonObject metadata;

                                        boolean showDownload = false;

                                        status = getStatus(item.getStatus());
                                        if (status == DownloadProgress.Status.SUCCESSFUL
                                                && item.getStatus().equals(CAFConstants.DOWNLOAD_REQUEST_STATUS.COMPLETED)) {

                                            // if iswatermarked and there is a sasurl that is valid, add that url
                                            // if it is not watermarked, show the download with no url
                                            // if there is a sasurl that is not valid, show without a url
                                            if (item.isWatermarkNeeded()) {
                                                showDownload = true;

                                                String _url = item.getSasUrl();
                                                if (StringUtils.isNotEmpty(_url) && CAFUtils.CheckExternalURL(_url)) {
                                                    url = item.getSasUrl();
                                                } else {
                                                    item.setStatus(CAFConstants.DOWNLOAD_REQUEST_STATUS.ERROR);
                                                }
                                            } else {
                                                String content_dam = "/content/dam/";
                                                url = content_dam + item.getAssetUrl().split(content_dam)[1] + ".renditions/original/download/asset.rendition";
                                            }
                                        }

                                        Asset asset = null;
                                        DownloadAssetAndMetadata downloadAssetAndMetadata = getDetailsPageUrl(item.getPath());
                                        if (null != downloadAssetAndMetadata) {
                                            detailsPageUrl = downloadAssetAndMetadata.getDetailsPageUrl();
                                            asset = downloadAssetAndMetadata.getAsset();
                                        }

                                        String successText = item.getFileName();
                                        successes.add(successText);

                                        metadata = CAFUtils.getPrimaryAssetMetadata(asset);
                                        metadataItems.add(metadata);

                                        String thumbnailUrl;
                                        if (StringUtils.isEmpty(item.getPath())) {
                                            thumbnailUrl = CAFConstants.CAF_PLACEHOLDER_IMAGE_FOLDER_THUMBNAILS;
                                        } else {
                                            thumbnailUrl = item.getPath() + ".renditions/list/asset.rendition";
                                        }

                                        showRetry = getShowRetry(status, inStartTime);

                                        CustomPlaceholderDownloadEntry entry = new CustomPlaceholderDownloadEntry(
                                                request,
                                                downloadRequest.getUser().getUid(),
                                                downloadRequest.getUser().getEmail(),
                                                downloadRequest.getUser().getName(),
                                                item.getFileName(),
                                                downloadRequest.getId(),
                                                downloadRequest.getAemRequestId(),
                                                status,
                                                1,
                                                url,
                                                item.getPath(),
                                                detailsPageUrl,
                                                thumbnailUrl,
                                                item.isWatermarkNeeded(),
                                                showDownload,
                                                showRetry,
                                                true,
                                                strStartTime,
                                                strEndTime,
                                                metadataItems);

                                        entry.setArchive(false);

                                        entry.setSuccesses(successes);
                                        entry.setFailures(failures);

                                        entry.setFileSizeInBytes(item.getFileSizeInBytes());

                                        activeDownloads.add(entry);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return Collections.unmodifiableList(activeDownloads);
    }

    private boolean getShowRetry(DownloadProgress.Status status, Instant inStartTime) {
        boolean showRetry = false;

        if ((isAdmin && requestDownloadServletConfig.isAllow_admin_retry())
            || (!isAdmin && requestDownloadServletConfig.isAllow_user_retry())) {
            showRetry = (status != DownloadProgress.Status.PROCESSING && status != DownloadProgress.Status.SUCCESSFUL)
                    || (status != DownloadProgress.Status.SUCCESSFUL
                    && inStartTime.isBefore(Instant.now().minus(Duration.ofMinutes(
                    requestDownloadServletConfig.getProcessing_minutes_retry_threshold()
            ))));
        }

        return showRetry;
    }

    private DownloadAssetAndMetadata getDetailsPageUrl(String path) {
        DownloadAssetAndMetadata downloadAssetAndMetadata = null;

        try {
            Config ascConfig = request.adaptTo(Config.class);

            Resource resource = request.getResourceResolver().getResource(path);
            if (null != resource) {
                AssetModel assetModel = this.modelFactory.getModelFromWrappedRequest(request, resource, AssetModel.class);

                if (null != assetModel) {
                    Asset asset = assetModel.getAsset();
                    if (null != asset) {
                        downloadAssetAndMetadata = new DownloadAssetAndMetadata();
                        downloadAssetAndMetadata.setAsset(asset);
                        downloadAssetAndMetadata.setDetailsPageUrl(assetDetailsResolver.getFullUrl(ascConfig, assetModel));
                        downloadAssetAndMetadata.setAssetPath(path);
                    }
                }
            }
        } catch (Exception e) {
            logger.warn("cannot get asset details url for download with path {}. does resource exist?", path, e);
        }

        return downloadAssetAndMetadata;
    }

    private DownloadAssetAndMetadata getDetailsPageUrlFromName(String name, AzureDownloadRequestModel downloadRequest) {

        StringBuilder allPaths = new StringBuilder();
        for (AzureDownloadItemModel success : downloadRequest.getAssetDownloadItems()) {
            if (name.equals(success.getFileName()) || name.startsWith(success.getFileName())) { // .tif gets renamed to .tiff
                return getDetailsPageUrl(success.getPath());
            }
            if (allPaths.length() > 0) {
                allPaths.append(",");
            }
            allPaths.append(success.getPath());
        }

        logger.warn("cannot map downloads request to name {} for user {}. does resource exist? aem id {} | paths: {}",
                name, downloadRequest.getUser().getEmail(), downloadRequest.getAemRequestId(), allPaths);

        return null;
    }

    private DownloadProgress.Status getStatus(CAFConstants.DOWNLOAD_REQUEST_STATUS itemStatus) {

        DownloadProgress.Status status = null;

        switch (itemStatus) {
            case FAILED:
                status = DownloadProgress.Status.FAILED;
                break;
            case COMPLETED:
                status = DownloadProgress.Status.SUCCESSFUL;
                break;
            default:
                status = DownloadProgress.Status.PROCESSING;
                break;
        }

        return status;
    }

    /**
     * Collect the downloadIds the user provides to let AEM know which DownloadEntries should be returned.
     *
     * @param request the request
     * @return the list of downloadIds the user should be able to request access to.
     */
    private List<String> getAllowedDownloadIds(final SlingHttpServletRequest request) {
        RequestParameter[] requestParameters = request.getRequestParameters(REQ_PARAM_DOWNLOAD_IDS);

        if (requestParameters != null) {
            return Arrays.stream(requestParameters).map(rp -> rp.getString()).collect(Collectors.toList());
        }

        return Collections.emptyList();
    }

    private AzureUserDownloadsListModel getAzureDownloadsListModel(String userId, SlingHttpServletRequest req) {

        AtomicReference<AzureUserDownloadsListModel> atomicDownloadsModel = new AtomicReference<>(new AzureUserDownloadsListModel());

        String hostname = "";

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
            // get hostname via externalizer
            URL _url;
            if (this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
                _url = new URL(externalizer.authorLink(serviceResourceResolver, CAFConstants.BACKSLASH));
            } else {
                _url = new URL(externalizer.publishLink(serviceResourceResolver, CAFConstants.BACKSLASH));
            }
            hostname = _url.getHost();
        } catch (MalformedURLException e) {
            logger.error("error getting email address for user {}", userId);
        }

        Gson gson = new GsonBuilder()
                .setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();

        try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
            final String azureGetCollectionsUrl = azureFunctionsConfig.getAzure_base_url() + (isAdmin ? CAFConstants.AZURE_URI_GET_DOWNLOADS_LIST : CAFConstants.AZURE_URI_GET_USER_DOWNLOADS_LIST);
            final String azureCode = azureFunctionsConfig.getAzure_key();
            final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;
            final String sortOrder = req.getParameter(CAFConstants.SORT_ORDER);
            final String sortDirection = req.getParameter(CAFConstants.SORT_DIRECTION);

            String days = "";
            if (isAdmin) {
                days = String.valueOf(requestDownloadServletConfig.getNumber_of_days_for_admin_downloads_history());
            } else {
                days = String.valueOf(requestDownloadServletConfig.getNumber_of_days_for_downloads_history());
            }
            URIBuilder builder = new URIBuilder(azureGetCollectionsUrl);
            builder.setParameter("d", days);

            if (!isAdmin) {
                builder.setParameter("h", hostname);
            }

            if (StringUtils.isNotEmpty(userId)) {
                builder.setParameter("i", userId);
            }

            if (StringUtils.isNotEmpty(sortOrder)) {
                builder.setParameter("s", sortOrder);
            }

            if (StringUtils.isNotEmpty(sortDirection)) {
                builder.setParameter("sd", sortDirection);
            }

            HttpGet httpGet = new HttpGet(builder.build());
            httpGet.setHeader("Accept", CAFConstants.APPLICATION_JSON);
            httpGet.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
            httpGet.setHeader(azureKeyHeader, azureCode);

            httpClient.execute(httpGet, response -> {
                if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {

                    BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
                    atomicDownloadsModel.set(gson.fromJson(reader, AzureUserDownloadsListModel.class));

                } else {
                    String reason = response.getStatusLine().getReasonPhrase();
                    logger.error("error from Azure get collections api: " + reason);
                }
                return response;
            });
        } catch (IOException | RuntimeException | URISyntaxException e) {
            String msg = "An error occurred getting user downloads from Azure";
            logger.error(msg, e);
        }

        return atomicDownloadsModel.get();
    }

    @Nonnull
    @Override
    public String getExportedType() {
        return RESOURCE_TYPE;
    }
}