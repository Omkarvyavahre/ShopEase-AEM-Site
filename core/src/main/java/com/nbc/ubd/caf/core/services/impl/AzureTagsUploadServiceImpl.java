package com.nbc.ubd.caf.core.services.impl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureTagsUpload.AzureTagModel;
import com.nbc.ubd.caf.core.pojos.AzureTagsUpload.AzureTagsUploadModel;
import com.nbc.ubd.caf.core.services.AzureTagsUploadService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.SchemaTagFieldResolverUtils;
import org.apache.http.HttpEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Component(service = AzureTagsUploadService.class, immediate = true, property = {
		Constants.SERVICE_DESCRIPTION + "=Azure Tags Upload Service" })
public class AzureTagsUploadServiceImpl implements AzureTagsUploadService {

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private final static String ROOT_JCR_CAF_TAGS_PATH = "/content/cq:tags/caf-tags/";

	@Override
	public void UpdateTagsInAzure(String runmode) {

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			Resource tagRoot = serviceResourceResolver.getResource(CAFConstants.CAF_TAGS_ROOT);
			if (tagRoot == null) {
				logger.warn("Tag root not found at {}", CAFConstants.CAF_TAGS_ROOT);
				return;
			}

			// get tags from the CAF metadata schema (as applied to the root /content/dam/caf folder)
			ConcurrentHashMap<String, String> schemaTagsMap = SchemaTagFieldResolverUtils.GetSchemaTagsMap(CAFConstants.CAF_DAM_ROOT, serviceResourceResolver);

			// build the tags model based on the mapping of caf tags under /content/cq:tags/caf-tags and their mapping in the schema, e.g. caf:studio
			List<AzureTagModel> tagList = new ArrayList<>();
			collectTags(tagRoot, tagList, schemaTagsMap);

			sendTagsToAzure(tagList, runmode);
		} catch (IOException e) {
			logger.error("Failed to process tag changes", e);
		}
	}

	private void collectTags(Resource root, List<AzureTagModel> tagList, ConcurrentHashMap<String, String> schemaTagsMap) {
		for (Resource tag : root.getChildren()) {
			ValueMap props = tag.getValueMap();

			String tagPath = tag.getPath();
			String tagId = tagPath.replace(ROOT_JCR_CAF_TAGS_PATH, "");

			AzureTagModel azTag = new AzureTagModel();
			azTag.setTagId("caf-tags:" + tagId);
			azTag.setDisplayName(props.get("jcr:title", tag.getName()));
			azTag.setTaxonomyPath(Arrays.asList(tagId.split("/")));
			azTag.setProperty(getSchemaPropertyName(tagId, schemaTagsMap));
			azTag.setSuggestedBoost(props.get("caf-tag-suggested-boost", 0));
			azTag.setSynonyms(asList(props.get("caf-tag-synonyms", String[].class)));
			azTag.setExamples(asList(props.get("caf-tag-examples", String[].class)));
			azTag.setUseCases(asList(props.get("caf-tag-usecases", String[].class)));
			tagList.add(azTag);

			// Recursive call
			collectTags(tag, tagList, schemaTagsMap);
		}
	}

	private static List<String> asList(String[] arr) {
		return arr == null ? Collections.emptyList() : Arrays.asList(arr);
	}

	private static String getSchemaPropertyName(String tagId, ConcurrentHashMap<String, String> schemaTagsMap) {
		String schemaPropertyName = "";

		try {
			String parentPath = ROOT_JCR_CAF_TAGS_PATH + tagId.split("/")[0];
			schemaPropertyName = schemaTagsMap.get(parentPath);
		}
		catch (Exception ignored) {}

		return schemaPropertyName;
	}

	private void sendTagsToAzure(List<AzureTagModel> tagData, String runmode) throws IOException {

		AzureTagsUploadModel tagsUploadModel = new AzureTagsUploadModel();
		tagsUploadModel.setRunMode(runmode.toLowerCase());
		tagsUploadModel.setTags(tagData);

		try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
			final String azureUploadUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_upload_tags_uri();
			final String azureCode = azureFunctionsConfig.getAzure_key();
			final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

			HttpPost httpPost = new HttpPost(azureUploadUrl);
			httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
			httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
			httpPost.setHeader(azureKeyHeader, azureCode);

			Gson gson = new GsonBuilder()
					.setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();
			String payload = gson.toJson(tagsUploadModel);
			HttpEntity stringEntity = new StringEntity(payload, ContentType.APPLICATION_JSON);
			httpPost.setEntity(stringEntity);

			int statusCode = httpClient.execute(httpPost).getStatusLine().getStatusCode();
			if (statusCode != 200 && statusCode != 201) {
				throw new IOException("Azure Blob upload failed with HTTP " + statusCode);
			}

			logger.info("Successfully uploaded tag data to Azure Blob");
		}
	}
}
