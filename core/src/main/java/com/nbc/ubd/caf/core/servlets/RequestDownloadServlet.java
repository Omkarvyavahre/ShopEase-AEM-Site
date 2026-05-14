package com.nbc.ubd.caf.core.servlets;

import com.day.cq.dam.api.DamConstants;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.PerfTestConfig;
import com.nbc.ubd.caf.core.config.RequestDownloadServletConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AllowedDownloads;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadAssetSettingsModel;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadItemModel;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadRequestModel;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadRequestZipFileModel;
import com.nbc.ubd.caf.core.pojos.AzureUserModel;
import com.nbc.ubd.caf.core.pojos.WatermarkInfo;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to get accept download requests to send to Azure",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/requestdownload", methods = HttpConstants.METHOD_POST)
public class RequestDownloadServlet extends SlingAllMethodsServlet {

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	@Reference
	private transient RequestDownloadServletConfig requestDownloadServletConfig;

	@Reference
	private transient PerfTestConfig perfTestConfig;

	@Reference
	private transient JobManager jobManager;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass());

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

		long start = System.currentTimeMillis();
		UUID uuid = UUID.randomUUID();

		final String msgAttribute = CAFConstants.MSG;

		/* sample "assets" json input
			{
				"assetDownloadItems": [{
						"assetUrl": "/content/dam/caf/en/sample1.pptx"
					}
				],
				"user": {
					  "email": "user@email.com",
					  "name": "Jane Doe"
				},
				"isTest": true,
				"testGroupId": "1234"
			}
		 */

		JsonObject returnObject = new JsonObject();
		boolean accessAllowed = true;
		AtomicBoolean anyWatermarkRequired = new AtomicBoolean(false);

		AtomicInteger status = new AtomicInteger();
		AtomicReference<String> azureId = new AtomicReference<>();

		Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
		JsonObject obj = reqInput.getLeft();
		if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
			return;
		}

        // confirm that the user has access to download the asset, and whether watermarking is required
        AzureDownloadRequestModel downloadRequest = new Gson().fromJson(obj, AzureDownloadRequestModel.class);

        downloadRequest.setHost(req.getServerName());

        if (null != downloadRequest.getAssetDownloadItems()) {

            Collection<AzureDownloadItemModel> downloadRequestItems = downloadRequest.getAssetDownloadItems();
            if (!downloadRequestItems.isEmpty()) {

                // need an administrative resolver to check group membership
                try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                    ResourceResolver userResourceResolver = req.getResourceResolver();
                    UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);
                    String targetUserId = userResourceResolver.getUserID();

                    if (null != targetUserId && null != serviceUserManager) {

                        String requestUserId = targetUserId;

                        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
                            // adjust user info if this is an administrative retry attempt, which is an author-only request with an existing id
                            if (StringUtils.isNotEmpty(downloadRequest.getId())) {
                                if (!requestUserId.equalsIgnoreCase(downloadRequest.getUser().getUid())) {
                                    // confirm that the current user is an admin
                                    User requestUser = (User) serviceUserManager.getAuthorizable(requestUserId);
                                    Group adminGroup = (Group) serviceUserManager.getAuthorizable(CAFConstants.ADMINISTRATORS_GROUP_NAME);
                                    if (CAFUtils.UserAndGroupUtils.recursiveIsMember(adminGroup, requestUser)) {
                                        // assign the target user
                                        targetUserId = downloadRequest.getUser().getUid();
                                        logger.info("{} administrative retry request by {} for {}", downloadRequest.getAemRequestId(), requestUserId, targetUserId);
                                    }
                                }
                            }
                        }

                        if (StringUtils.isEmpty(downloadRequest.getAemRequestId())) {
                            // create and set a new aem request id
                            downloadRequest.setAemRequestId(UUID.randomUUID().toString());
                        }

                        boolean isValidUser = false;

                        User targetUser = (User) serviceUserManager.getAuthorizable(targetUserId);
                        if (null != targetUser) {

                            AzureUserModel user = null;

                            // confirm id
                            if (targetUserId.equalsIgnoreCase(downloadRequest.getUser().getUid())) {
                                user = downloadRequest.getUser();

                                // confirm email
                                if (targetUser.hasProperty(CAFConstants.PROFILE_EMAIL)) {
                                    if (targetUser.getProperty(CAFConstants.PROFILE_EMAIL)[0].getString().equalsIgnoreCase(downloadRequest.getUser().getEmail())) {
                                        isValidUser = true;
                                    }
                                } else {
                                    // handle test scenarios where user does not have an email address
                                    logger.warn("{} no email address on user account profile for user with id: {}", downloadRequest.getAemRequestId(), targetUserId);
                                    user.setEmail(targetUserId);
                                    downloadRequest.setUser(user);
                                    isValidUser = true;
                                }
                            }

                            if (!isValidUser) {
                                status.set(HttpStatus.SC_UNAUTHORIZED);
                                accessAllowed = false;
                            }

                            if (accessAllowed) {
                                // check and set test mode
                                if (!downloadRequest.isTest()) {
                                    if (perfTestConfig.isPerf_test_mode()) {
                                        downloadRequest.setTest(true);
                                    }
                                }

                                logger.debug("{} timer: {} with {} assets for {}", downloadRequest.getAemRequestId(), uuid, downloadRequest.getAssetDownloadItems().size(), targetUserId);

                                logger.debug("{} timer: {} before validateAccessToAssets | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                start = System.currentTimeMillis();

                                // check whether the user is denied access to download
                                AllowedDownloads allowedDownloads = validateAccessToAssets(downloadRequestItems, targetUser, serviceUserManager, serviceResourceResolver);

                                logger.debug("{} timer: {} after validateAccessToAssets | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                start = System.currentTimeMillis();

                                if (allowedDownloads.getNumAssetsWithAllowedAccess() == 0) {
                                    // return 401
                                    status.set(HttpStatus.SC_UNAUTHORIZED);
                                    accessAllowed = false;

                                } else if (allowedDownloads.getNumAssetsWithAllowedAccess() < allowedDownloads.getTotalAssets()) {
                                    // return 206 meaning there are some assets the user has no access to
                                    status.set(HttpStatus.SC_PARTIAL_CONTENT);

                                    // apply adjusted array
                                    downloadRequest.setAssetDownloadItems(allowedDownloads.getAllowedDownloadItems());
                                } else if (allowedDownloads.getNumAssetsWithAllowedAccess() == allowedDownloads.getTotalAssets()) {
                                    // return 304 meaning payload not modified, user can access all assets requested
                                    status.set(HttpStatus.SC_NOT_MODIFIED);
                                }

                                if (accessAllowed) {
                                    logger.debug("{} timer: {} before setFileDetails | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                    start = System.currentTimeMillis();
                                    // apply file path, name, size, and watermark requirements to allowed, requested assets
                                    downloadRequest = setFileDetails(downloadRequest, serviceResourceResolver);
                                    logger.debug("{} timer: {} after setFileDetails | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                    start = System.currentTimeMillis();

                                    // any allowed assets need watermark?
                                    // 1. Extract asset paths using streams
                                    List<String> assetPaths = allowedDownloads.getAllowedDownloadItems().stream()
                                            .map(AzureDownloadItemModel::getPath)
                                            .collect(Collectors.toList());

                                    // 2. Get watermark info in batch
                                    List<WatermarkInfo> watermarkInfos = CAFUtils.Watermarking.getWatermarkingAndRestrictionsInfoInBatch(
                                            assetPaths,
                                            targetUser,
                                            serviceUserManager,
                                            serviceResourceResolver
                                    );

                                    // 3. Build a map for quick lookups: assetPath -> WatermarkInfo
                                    Map<String, WatermarkInfo> watermarkInfoMap = watermarkInfos.stream()
                                            .collect(Collectors.toMap(
                                                    WatermarkInfo::getAssetPath,
                                                    Function.identity()
                                            ));

                                    // Update allowed downloads with watermark required status
                                    allowedDownloads.setAllowedDownloadItems(
                                            allowedDownloads.getAllowedDownloadItems().stream()
                                                    .peek(item -> {
                                                        WatermarkInfo watermarkInfo = watermarkInfoMap.get(item.getPath());
                                                        if (watermarkInfo != null && watermarkInfo.isWatermarkRequired()) {
                                                            item.setWatermarkNeeded(true);
                                                            anyWatermarkRequired.set(true);
                                                        }
                                                    })
                                                    .collect(Collectors.toList())
                                    );

                                    for (AzureDownloadItemModel downloadItemModel : allowedDownloads.getAllowedDownloadItems()) {
                                        for (WatermarkInfo watermarkInfo : watermarkInfos) {
                                            if (watermarkInfo.getAssetPath().equals(downloadItemModel.getPath())) {
                                                AzureDownloadAssetSettingsModel assetSettingsModel = getAzureDownloadAssetSettingsModel(watermarkInfo);
                                                downloadItemModel.setAssetSettingsModel(assetSettingsModel);
                                                break;
                                            }
                                        }
                                    }

                                    if (anyWatermarkRequired.get()) {
                                        returnObject.addProperty(msgAttribute, CAFConstants.CAF_WATERMARK_REQUIRED);

                                        // add log entries for extra auditing
                                        for (AzureDownloadItemModel downloadItem : allowedDownloads.getAllowedDownloadItems()) {
                                            logger.info("{} user {} requested watermarked download: {} for {}", downloadRequest.getAemRequestId(), targetUserId, downloadItem, targetUserId);
                                        }
                                    } else {
                                        returnObject.addProperty(msgAttribute, CAFConstants.CAF_WATERMARK_NOT_REQUIRED);

                                        // start audit entry jobs
                                        logger.debug("{} timer: {} before addAuditEntryFromPublishToAuthorForDownload | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                        start = System.currentTimeMillis();
                                        List<String> paths = new ArrayList<>();
                                        for (AzureDownloadItemModel downloadItem : allowedDownloads.getAllowedDownloadItems()) {
                                            String path = downloadItem.getPath();
                                            paths.add(path);
                                            logger.info("{} user {} is direct downloading the following with no watermark: {}", downloadRequest.getAemRequestId(), targetUserId, path);
                                        }
                                        if (runModesConfig.getRunModes().contains(CAFConstants.PUBLISH)) {
                                            Map<String, Object> message = new HashMap<>();
                                            message.put(CAFConstants.MULTI_ASSET_PATHS, paths.toArray(new String[0]));
                                            message.put(CAFConstants.USER_ID, targetUserId);

                                            jobManager.addJob(CAFConstants.TOPIC_AUDIT_ENTRIES_PUBLISH_TO_AUTHOR, message);
                                        }
                                    }
                                    logger.debug("{} timer: {} after addAuditEntryFromPublishToAuthorForDownload | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                    start = System.currentTimeMillis();

                                    if (!anyWatermarkRequired.get()) {
                                        downloadRequest.setSkipWatermarking(true);
                                        downloadRequest.setStatus(CAFConstants.DOWNLOAD_REQUEST_STATUS.PROCESSING);
                                        for (AzureDownloadItemModel downloadItem : allowedDownloads.getAllowedDownloadItems()) {
                                            downloadItem.setStatus(CAFConstants.DOWNLOAD_REQUEST_STATUS.COMPLETED);
                                        }
                                    }

                                    // set early zip info if multiple files
                                    if (allowedDownloads.getAllowedDownloadItems().size() > 1) {
                                        AzureDownloadRequestZipFileModel zipInfo = new AzureDownloadRequestZipFileModel();

                                        zipInfo.setBlobPath(CAFConstants.FILENAME_PENDING);
                                        downloadRequest.setSortFileName(CAFConstants.FILENAME_PENDING);
                                        zipInfo.setNumberOfFiles(allowedDownloads.getAllowedDownloadItems().size());
                                        downloadRequest.setZipFileInfo(zipInfo);
                                    } else {
                                        Optional<AzureDownloadItemModel> firstItem = allowedDownloads.getAllowedDownloadItems().stream().findFirst();
                                        if (firstItem.isPresent()) {
                                            downloadRequest.setSortFileName(firstItem.get().getFileName());
                                        }
                                    }

                                    logger.debug("{} timer: {} before azure call | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                    start = System.currentTimeMillis();
                                    // apply adjusted urls, in case any were removed earlier because user has no access to them
                                    try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
                                        final String azureDownloadsUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_request_download_uri();
                                        final String azureCode = azureFunctionsConfig.getAzure_key();
                                        final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

                                        HttpPost httpPost = new HttpPost(azureDownloadsUrl);
                                        httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                                        httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
                                        httpPost.setHeader(azureKeyHeader, azureCode);

                                        Gson gson = new GsonBuilder()
                                                .setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();
                                        String payload = gson.toJson(downloadRequest);
                                        HttpEntity stringEntity = new StringEntity(payload, ContentType.APPLICATION_JSON);
                                        httpPost.setEntity(stringEntity);

                                        boolean finalAnyWatermarkRequired = anyWatermarkRequired.get();
                                        AzureDownloadRequestModel finalDownloadRequest = downloadRequest;
                                        httpClient.execute(httpPost, response -> {
                                            if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
                                                returnObject.addProperty(msgAttribute, "success");
                                                BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
                                                azureId.set(new Gson().fromJson(reader, String.class));

                                                if (finalAnyWatermarkRequired) {
                                                    status.set(HttpStatus.SC_OK);
                                                }
                                            } else {
                                                String reason = response.getStatusLine().getReasonPhrase();
                                                returnObject.addProperty(msgAttribute, reason);
                                                status.set(response.getStatusLine().getStatusCode());
                                                logger.error("{} error from Azure downloads service: {}", finalDownloadRequest.getAemRequestId(), reason);
                                            }
                                            return response;
                                        });

                                    } catch (IOException | RuntimeException e) {
                                        String msg = downloadRequest.getAemRequestId() + " An error occurred posting to author creating a new user registration node";
                                        logger.error(msg, e);
                                        returnObject.addProperty(msgAttribute, msg);
                                        status.set(HttpStatus.SC_INTERNAL_SERVER_ERROR);
                                    }
                                    logger.debug("{} timer: {} after azure call | {} ms for {}", downloadRequest.getAemRequestId(), uuid, System.currentTimeMillis() - start, targetUserId);
                                }
                            }
                        }
                    }
                } catch (RepositoryException e) {
                    logger.error("{} error in checking if user has access to download asset", downloadRequest.getAemRequestId(), e);
                }

            }
        }

        returnObject.addProperty(CAFConstants.AZURE_ID, azureId.get());
		returnObject.addProperty(CAFConstants.STATUS, status.get());

		// return
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {} servlet {}", this.getClass(), returnObject);

	}

    private static AzureDownloadAssetSettingsModel getAzureDownloadAssetSettingsModel(WatermarkInfo watermarkInfo) {
        AzureDownloadAssetSettingsModel assetSettingsModel = new AzureDownloadAssetSettingsModel();
        assetSettingsModel.setPath(watermarkInfo.getAssetPath());
        assetSettingsModel.setPagelevel(watermarkInfo.getPagelevel());
        assetSettingsModel.setPagelevelPageNumbers(watermarkInfo.getPagelevelPageNumbers());
        assetSettingsModel.setImagelevel(watermarkInfo.getImagelevel());
        assetSettingsModel.setImagelevelPageNumbers(watermarkInfo.getImagelevelPageNumbers());
        assetSettingsModel.setImagelevelFileTypes(watermarkInfo.getImagelevelFileTypes());
        assetSettingsModel.setWmFormattingFontStyle(watermarkInfo.getFormattingFontStyle());
        assetSettingsModel.setWmFormattingStyle(watermarkInfo.getFormattingStyle());
        assetSettingsModel.setWmFormattingText(watermarkInfo.getFormattingText());
        assetSettingsModel.setWmFormattingWeight(watermarkInfo.getFormattingWeight());
        return assetSettingsModel;
    }

    private AzureDownloadRequestModel setFileDetails(AzureDownloadRequestModel downloadRequest, ResourceResolver serviceResourceResolver) throws UnsupportedEncodingException, RepositoryException {

			for (AzureDownloadItemModel downloadRequestItem : downloadRequest.getAssetDownloadItems()) {
				String path = CAFConstants.CAF_DAM_ROOT + StringUtils.substringAfter(downloadRequestItem.getAssetUrl(), CAFConstants.CAF_DAM_ROOT);
				path = URLDecoder.decode(path, StandardCharsets.UTF_8.name());

				downloadRequestItem.setPath(path);

				downloadRequestItem.setFileName(StringUtils.substringAfterLast(path, CAFConstants.BACKSLASH));

				// get and set asset size
				Resource metadataNodeResource = serviceResourceResolver.getResource(path + "/" + CAFConstants.JCR_CONTENT_METADATA);
				if (null != metadataNodeResource) {
                    Node node = metadataNodeResource.adaptTo(Node.class);
                    long assetSize = CAFUtils.getPropertyValueAsLong(DamConstants.DAM_SIZE, node);
                    downloadRequestItem.setFileSizeInBytes(assetSize);

                    if (downloadRequest.getAssetDownloadItems().size() == 1) {
                        downloadRequest.setSortFileSize(assetSize);
                    }
                }
			}

		return downloadRequest;
	}

	private AllowedDownloads validateAccessToAssets(
			Collection<AzureDownloadItemModel> downloadItems,
			User currentUser,
			UserManager serviceUserManager,
			ResourceResolver serviceResourceResolver) throws RepositoryException {

		// 1. Extract asset paths using streams. Parse out URL hostname prefixes before checking.
		List<String> assetPaths = downloadItems.stream()
				.map(AzureDownloadItemModel::getAssetUrl)
				.map(url -> CAFConstants.CAF_DAM_ROOT + StringUtils.substringAfter(url, CAFConstants.CAF_DAM_ROOT))
				.collect(Collectors.toList());

		// 2. Validate the paths (returns only those paths that are allowed)
		assetPaths = CAFUtils.validateAccessToDownloadMultipleAssets(assetPaths, currentUser, serviceUserManager, serviceResourceResolver);

		// 3. Create a set for O(1) lookups
		Set<String> allowedPaths = new HashSet<>(assetPaths);

		// 4. Filter original download items if their path is in the allowed set. Parse out URL hostname prefixes before checking.
		List<AzureDownloadItemModel> adjustedAssetUrls = downloadItems.stream()
				.filter(item -> {
					String assetUrl = item.getAssetUrl();
					// Remove the prefix from the URL before checking
					String processedUrl = CAFConstants.CAF_DAM_ROOT + StringUtils.substringAfter(assetUrl, CAFConstants.CAF_DAM_ROOT);
					return allowedPaths.contains(processedUrl);
				})
				.collect(Collectors.toList());

		// 5. Build and return the result
		AllowedDownloads result = new AllowedDownloads();
		result.setAllowedDownloadItems(adjustedAssetUrls);
		result.setTotalAssets(downloadItems.size());
		result.setNumAssetsWithAllowedAccess(adjustedAssetUrls.size());
		return result;
	}

}