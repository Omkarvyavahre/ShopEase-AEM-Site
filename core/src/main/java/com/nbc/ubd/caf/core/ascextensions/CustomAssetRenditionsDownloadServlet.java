package com.nbc.ubd.caf.core.ascextensions;

import com.adobe.aem.commons.assetshare.components.actions.ActionHelper;
import com.adobe.aem.commons.assetshare.content.AssetModel;
import com.adobe.aem.commons.assetshare.util.ExpressionEvaluator;
import com.adobe.aem.commons.assetshare.util.RequireAem;
import com.adobe.cq.dam.download.api.*;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureRequestIdsModel;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.request.RequestParameterMap;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.zone.ZoneRulesException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import static org.osgi.framework.Constants.SERVICE_RANKING;

@Component(
		immediate = true,
		service = Servlet.class,
		property = {
				"sling.servlet.methods=POST",
				"sling.servlet.resourceTypes=asset-share-commons/actions/download",
				"sling.servlet.resourceTypes=caf/components/asset-share-commons/modals/download",
				"sling.servlet.selectors=download-asset-renditions",
				"sling.servlet.extensions=zip",
				SERVICE_RANKING + ":Integer=" + Integer.MAX_VALUE
		}
)
public class CustomAssetRenditionsDownloadServlet extends SlingAllMethodsServlet {
	private static final Logger log = LoggerFactory.getLogger(CustomAssetRenditionsDownloadServlet.class);

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	private static final String DOWNLOAD_ASSETS = "assets";
	private static final String DOWNLOAD_ASSET_COUNT = "assetCount";
	private static final String DOWNLOAD_RENDITION_COUNT = "renditionCount";
	private static final String DOWNLOAD_ID = "id";

	private static final String REQ_KEY_TIME_ZONE = "timezone";
	private static final String REQ_KEY_ASSET_PATHS = "path";
	private static final String REQ_KEY_RENDITION_NAMES = "renditionName";

	private static final String PN_ALLOWED_RENDITION_NAMES = "allowedRenditionNames";
	public static final String PN_BASE_ARCHIVE_NAME_EXPRESSION = "archiveNameExpression";

	public static final String PARAM_ARCHIVE_NAME = "archiveName";
	public static final String PARAM_RENDITION_BY_ASSET_FOLDER = "groupRenditionsByAssetFolder";

	private static final String DOWNLOAD_ARCHIVE_NAME = PARAM_ARCHIVE_NAME;
	private static final String ZIP_EXTENSION = ".zip";

	@Reference(target="(distribution=cloud-ready)")
	private transient RequireAem requireAem;

	@Reference
	private transient ActionHelper actionHelper;

	@Reference
	private transient DownloadService downloadService;

	@Reference
	private transient DownloadApiFactory apiFactory;

	@Reference
	private transient ExpressionEvaluator expressionEvaluator;

	// added by wjb
	public static final String TARGET_TYPE = "asset-share-commons__named-rendition";
	public static final String PARAM_ASSET_PATH = "path";
	public static final String PARAM_RENDITION_NAME = "renditionName";
	public static final String PARAM_DOWNLOAD_COMPONENT_PATH = "downloadComponentPath";
	public static final String PARAM_USER_ID = "userId";

	@Override
	protected final void doPost(final SlingHttpServletRequest request, final SlingHttpServletResponse response) throws ServletException, IOException {
		final ValueMap componentProperties = request.getResource().getValueMap();

		final Collection<AssetModel> assetModels = actionHelper.getAssetsFromQueryParameter(request, REQ_KEY_ASSET_PATHS);

		final Collection<String> renditionNames = actionHelper.getAllowedValuesFromQueryParameter(request,
				REQ_KEY_RENDITION_NAMES,
				request.getResource().getValueMap().get(PN_ALLOWED_RENDITION_NAMES, new String[]{}));

		final String archiveName = evaluateArchiveName(
				componentProperties.get(PN_BASE_ARCHIVE_NAME_EXPRESSION, "Assets"),
				getZonedNowDateTime(ZonedDateTime.now(ZoneId.of("UTC")), request.getParameter(REQ_KEY_TIME_ZONE)),
				assetModels,
				renditionNames);

		boolean groupRenditionsByAssetFolder = assetModels.size() > 1 && renditionNames.size() > 1;

		if (log.isDebugEnabled()) {
			log.debug("Requested assets to download: [ {} ]", StringUtils.join(assetModels.stream().map(AssetModel::getPath).toArray(), ", "));
			log.debug("Requested renditions to download: [ {} ]", StringUtils.join(renditionNames, ", "));
			log.debug("Archive name: [ {} ]", archiveName);
			log.debug("Group renditions by folder: [ {} ]", groupRenditionsByAssetFolder);
		}

		DownloadManifest manifest = apiFactory.createDownloadManifest();

		for (final AssetModel assetModel : assetModels) {
			addToDownloadManifest(assetModel, renditionNames, manifest, request.getResource(), archiveName, groupRenditionsByAssetFolder);
		}

		try {
			final String downloadId = downloadService.download(manifest, request.getResourceResolver());

			// custom CAF - call Azure to update the download request db object with the AEM ID, and zipfile info
			cafCustomUpdateAzureDownloadRequest(downloadId, request);

			if (log.isDebugEnabled()) {
				log.debug("AEM Download Framework Download Id: [ {} ]", downloadId);
			}

			response.setCharacterEncoding("UTF-8");
			response.setContentType("application/json;charset=UTF-8");
			response.getWriter().write(getResponseJson(downloadId,
					assetModels,
					manifest.getTargetCount(),
					archiveName).toString());

		} catch (DownloadException e) {
			throw new ServletException("Unable to initiate download", e);
		}
	}

	private void cafCustomUpdateAzureDownloadRequest(String downloadId, SlingHttpServletRequest request) {

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {

			RequestParameterMap requestParameterMap = request.getRequestParameterMap();
			if (!requestParameterMap.isEmpty() && requestParameterMap.containsKey(CAFConstants.AZURE_ID)) {
				RequestParameter[] param = requestParameterMap.getValues(CAFConstants.AZURE_ID);
				if (null != param && param.length > 0) {
					String azureRequestId = requestParameterMap.get(CAFConstants.AZURE_ID)[0].getString();
					AzureRequestIdsModel requestIds = new AzureRequestIdsModel();
					requestIds.setAemRequestId(downloadId);
					requestIds.setAzureRequestId(azureRequestId);

					final String azureDownloadsUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_update_download_id_uri();
					final String azureCode = azureFunctionsConfig.getAzure_key();
					final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

					HttpPost httpPost = new HttpPost(azureDownloadsUrl);
					httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
					httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
					httpPost.setHeader(azureKeyHeader, azureCode);

					Gson gson = new GsonBuilder()
							.setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();
					String payload = gson.toJson(requestIds);
					HttpEntity stringEntity = new StringEntity(payload, ContentType.APPLICATION_JSON);
					httpPost.setEntity(stringEntity);

					httpClient.execute(httpPost, response -> {
						if (response.getStatusLine().getStatusCode() != HttpStatus.SC_OK) {
							String reason = response.getStatusLine().getReasonPhrase();
							log.error("error from Azure update ids service: {}", reason);
						}
						return response;
					});
				}
			}
		} catch (IOException | RuntimeException e) {
			String msg = "An error occurred posting to author creating a new user registration node";
			log.error(msg, e);
		}
	}

	private void addToDownloadManifest(final AssetModel asset,
									   final Collection renditionNames,
									   final DownloadManifest manifest,
									   final Resource downloadComponentResource,
									   final String archiveName,
									   final boolean groupRenditionsByAssetFolder) {

		if (log.isDebugEnabled()) {
			log.debug("Adding Download to Manifest for [ {} ]", asset.getPath());
		}

		renditionNames.forEach(renditionName -> {

			if (log.isDebugEnabled()) {
				log.debug("Adding Download Rendition to Manifest for [ {} ]", renditionName);
			}

			final Map<String, Object> renditionParameters = new HashMap();


			renditionParameters.put(PARAM_ASSET_PATH, asset.getPath());
			renditionParameters.put(PARAM_RENDITION_NAME, renditionName);
			renditionParameters.put(PARAM_ARCHIVE_NAME, archiveName);
			renditionParameters.put(PARAM_RENDITION_BY_ASSET_FOLDER, groupRenditionsByAssetFolder);
			renditionParameters.put(PARAM_DOWNLOAD_COMPONENT_PATH, downloadComponentResource.getPath());
			renditionParameters.put(PARAM_USER_ID, asset.getResource().getResourceResolver().getUserID());

			if (log.isDebugEnabled()) {
				log.debug("Download Target rendition [ {} ] parameters for [ {} ]", renditionName, TARGET_TYPE);

				renditionParameters.entrySet().stream().forEach(renditionParameter -> {
					log.debug("Rendition [ {} ] parameter: [ {} ] -> [ {} ]", renditionName, renditionParameter.getKey(), renditionParameter.getValue());
				});
			}

			final DownloadTarget downloadTarget = apiFactory.createDownloadTarget(
					TARGET_TYPE,
					renditionParameters);

			manifest.addTarget(downloadTarget);
		});
	}

	private JsonObject getResponseJson(final String downloadId, final Collection<AssetModel> assetModels, final int downloadRenditionCount, final String archiveName) {
		final JsonObject json = new JsonObject();

		final JsonArray assetsJsonArray = new JsonArray();

		assetModels.forEach(assetModel -> { assetsJsonArray.add(assetModel.getPath());});

		/** This JSON is considered an API - Do not remove/change key/vales **/

		json.addProperty(DOWNLOAD_ID, downloadId);
		json.add(DOWNLOAD_ASSETS, assetsJsonArray);
		json.addProperty(DOWNLOAD_ASSET_COUNT, assetModels.size());
		json.addProperty(DOWNLOAD_RENDITION_COUNT, downloadRenditionCount);
		json.addProperty(DOWNLOAD_ARCHIVE_NAME, archiveName);

		return json;
	}

	protected ZonedDateTime getZonedNowDateTime(ZonedDateTime utcNow, String timeZoneId) {
		if (StringUtils.isNotBlank(timeZoneId)) {
			try {
				return utcNow.withZoneSameInstant(ZoneId.of(timeZoneId));
			} catch (ZoneRulesException e) {
				if (log.isWarnEnabled()) {
					log.warn("Time Zone Id [ {} ] invalid. Falling back to UTC.", utcNow.getZone().getId());
				}
			}
		}

		return utcNow;
	}

	private String evaluateArchiveName(String expression, ZonedDateTime now, Collection<AssetModel> assetModels, Collection<String> renditionNames) {
		expression = expressionEvaluator.evaluateAssetsRenditionsExpressions(expression, assetModels, renditionNames);
		expression = expressionEvaluator.evaluateDateTimeExpressions(expression, now);

		if (!StringUtils.endsWith(expression, ZIP_EXTENSION)) {
			expression += ZIP_EXTENSION;
		}

		return expression;
	}
}