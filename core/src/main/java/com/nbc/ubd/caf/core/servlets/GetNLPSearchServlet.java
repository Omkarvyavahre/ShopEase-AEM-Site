package com.nbc.ubd.caf.core.servlets;

import com.adobe.cq.dam.cfm.ContentElement;
import com.adobe.cq.dam.cfm.ContentFragment;
import com.google.gson.*;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import com.nbc.ubd.caf.core.utilities.TagTreeHelper;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.*;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import javax.servlet.http.Cookie;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Component(
		immediate = true,
		service = Servlet.class,
		property = {
				Constants.SERVICE_DESCRIPTION + "=CAF servlet: build ASC URI via Azure OpenAI Responses API with input_file for large tags and structured output (auto-upload on first run)",
				"service.ranking=1001"
		}
)
@SlingServletResourceTypes(
		resourceTypes = "caf/components/services/getnlpsearch",
		methods = HttpConstants.METHOD_POST
)
public class GetNLPSearchServlet extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	@Reference
	private transient RunModesConfig runModesConfig;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	// Cookie and session keys for server-side context reuse
	private static final String CTX_COOKIE = "nlp_ctx";             // "<promptHash>:<responseId>"
	private static final String SESS_PROMPT_HASH = "nlp_prompt_hash";
	private static final String SESS_RESPONSE_ID  = "nlp_response_id";

	// Where we persist the uploaded tags file metadata
	private static final String STORE_BASE_PATH   = "/var/caf/openai";
	private static final String STORE_NODE_PATH   = STORE_BASE_PATH + "/tags-file";
	private static final String PROP_HASH         = "hash";
	private static final String PROP_FILE_ID      = "fileId";

	// GA Files API version (separate surface from Responses preview)
	private static final String FILES_API_VERSION = "2025-04-01-preview";

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp) throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass().toString());

		Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
		JsonObject obj = reqInput.getLeft();
		if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
			return;
		}

		String userRequest = obj.get("p").getAsString();

		JsonObject returnObject = new JsonObject();

		// if nlp disabled, return a full text search uri based on the user's input
		if (!azureFunctionsConfig.isAzure_nlp_enabled()) {
			returnObject.addProperty("uri",
					"/content/asset-share-commons/"
							+ CAFUtils.getLocaleFromRequest(req)
							+ "/search.html"
							+ "?fulltext=" + userRequest);

			logger.debug("nlp requested, but nlp is disabled via azure config var. Returning fulltext search uri {}",
					returnObject.get("uri").getAsString());

			respondJson(resp, returnObject);
		}

		StringBuilder errorMsg = new StringBuilder()
				.append("Error processing your request. Please try again and contact support if the problem persists. Error(s): ");

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

			String fragmentPath = azureFunctionsConfig.getAzure_openai_nlp_prompt_fragment();

			// Load the NLP rules from the configured Content Fragment
			Resource fragmentResource = serviceResourceResolver.getResource(fragmentPath);
			if (fragmentResource == null) {
				errorMsg.append("Unable to find fragment ").append(fragmentPath).append(" ");
				logger.error(errorMsg.toString());
				respondJson(resp, returnObject);
				return;
			}

			ContentFragment fragment = fragmentResource.adaptTo(ContentFragment.class);
			if (fragment == null) {
				errorMsg.append("Unable to adapt fragment ").append(fragmentPath).append(" ");
				logger.error(errorMsg.toString());
				respondJson(resp, returnObject);
				return;
			}

			ContentElement body = fragment.getElement("content");
			if (body == null) {
				errorMsg.append("Unable to find body ").append(fragmentPath).append(" ");
				logger.error(errorMsg.toString());
				respondJson(resp, returnObject);
				return;
			}

			String html = body.getContent(); // master variation
			String systemPrompt = CAFUtils.htmlToPlain(html);

			// Compute a prompt signature and check for an existing server-side context id
			String promptHash = sha256Base64Url(systemPrompt);
			String previousResponseId = loadResponseContextId(req, promptHash);

			// If caller didn't pass a file ID, ensure we have one uploaded & cached
			try (CloseableHttpClient httpClient = HttpClients.createSystem()) {

				returnObject.addProperty("userPrompt", userRequest);

				final String azureNLPURI = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_nlp_uri();
				final String azureCode = azureFunctionsConfig.getAzure_key();
				final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

				HttpPost httpPost = new HttpPost(azureNLPURI);
				httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
				httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
				httpPost.setHeader(azureKeyHeader, azureCode);

				JsonObject payload = new JsonObject();
				payload.addProperty("systemPrompt", systemPrompt);
				payload.addProperty("userPrompt", URLDecoder.decode(userRequest, StandardCharsets.UTF_8));

				if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
					payload.addProperty("runMode", CAFConstants.AUTHOR);
				}
				else {
					payload.addProperty("runMode", CAFConstants.PUBLISH);
				}

				Gson gson = new GsonBuilder()
						.setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT).create();
				String strPayload = gson.toJson(payload);
				HttpEntity stringEntity = new StringEntity(strPayload, ContentType.APPLICATION_JSON);
				httpPost.setEntity(stringEntity);

				httpClient.execute(httpPost, response -> {
					if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
						int status = response.getStatusLine().getStatusCode();
						HttpEntity entity = response.getEntity();

						if (status == HttpStatus.SC_OK && entity != null) {
							String json = EntityUtils.toString(entity, StandardCharsets.UTF_8);
							JsonObject jsonObject = gson.fromJson(json, JsonObject.class);
							returnObject.addProperty("uri", jsonObject.get("uri").getAsString());
							returnObject.add("params", jsonObject.get("params").getAsJsonArray());
						} else {
							EntityUtils.consumeQuietly(entity);
							logger.error("Error processing your request. Please try again later. {}", status);
						}
					}
					return null;
				});
			} catch (IOException | RuntimeException e) {
				logger.error("Azure OpenAI error (upload or responses call)", e);
				returnObject.addProperty(CAFConstants.MSG, errorMsg.toString());
				resp.setStatus(HttpStatus.SC_INTERNAL_SERVER_ERROR);
			}

			respondJson(resp, returnObject);
			logger.trace("End of doPost() {}", this.getClass());
		}
	}

	// ---------------------- Upload & cache tags.json ----------------------

	/**
	 * Returns a cached Azure Files API file_id for tags.json, uploading it if
	 * it doesn't exist or if the tag catalog hash changed.
	 */
	private String getOrUploadTagsFileId(CloseableHttpClient httpClient,
										 ResourceResolver rr,
										 String endpoint,
										 String apiKey) {
		try {
			// 1) Build the tags JSON (nested name/value pairs) — project helper
			String tagsJson = TagTreeHelper.GetCAFTagsAsJson(rr);
			if (tagsJson == null || tagsJson.isEmpty()) {
				logger.warn("TagTreeHelper returned empty tags JSON; skipping file upload.");
				return null;
			}
			String newHash = sha256Base64Url(tagsJson);

			// 2) Read stored info from JCR
			Pair<String, String> stored = readStoredTagsInfo(rr);
			String oldHash  = stored.getLeft();
			String oldFileId= stored.getRight();

			if (newHash.equals(oldHash) && oldFileId != null && !oldFileId.isEmpty()) {
				// Hash unchanged: reuse existing file id
				return oldFileId;
			}

			// 3) Upload to Azure Files API (GA) as multipart/form-data
			String filesUrl = endpoint + "/openai/files?api-version=" + FILES_API_VERSION;
			HttpPost upload = new HttpPost(filesUrl);
			upload.setHeader("api-key", apiKey);

			HttpEntity mp = MultipartEntityBuilder.create()
					.addTextBody("purpose", "assistants")
					.addBinaryBody("file",
							tagsJson.getBytes(StandardCharsets.UTF_8),
							ContentType.APPLICATION_JSON,
							"tags.json")
					.build();
			upload.setEntity(mp);

			String respJson;
			try {
				respJson = EntityUtils.toString(httpClient.execute(upload).getEntity(), StandardCharsets.UTF_8);
			} catch (Exception ex) {
				logger.error("Failed uploading tags.json to Azure Files API", ex);
				return null;
			}

			JsonObject fileResp = JsonParser.parseString(respJson).getAsJsonObject();
			if (!fileResp.has("id")) {
				logger.error("Files API response missing 'id': {}", respJson);
				return null;
			}
			String fileId = fileResp.get("id").getAsString();

			// 4) Persist new (hash, fileId) to JCR
			writeStoredTagsInfo(rr, newHash, fileId);

			logger.info("Uploaded tags.json to Azure Files API; file_id={}", fileId);
			return fileId;
		} catch (Exception e) {
			logger.error("getOrUploadTagsFileId failed", e);
			return null;
		}
	}

	private Pair<String, String> readStoredTagsInfo(ResourceResolver rr) {
		try {
			Resource res = rr.getResource(STORE_NODE_PATH);
			if (res == null) return Pair.of(null, null);
			ValueMap vm = res.getValueMap();
			String hash   = vm.get(PROP_HASH, String.class);
			String fileId = vm.get(PROP_FILE_ID, String.class);
			return Pair.of(hash, fileId);
		} catch (Exception e) {
			logger.warn("readStoredTagsInfo error", e);
			return Pair.of(null, null);
		}
	}

	private void writeStoredTagsInfo(ResourceResolver rr, String hash, String fileId) {
		try {
			// Ensure /var/caf/openai exists
			ensureFolder(rr, "/var");
			ensureFolder(rr, "/var/caf");
			ensureFolder(rr, STORE_BASE_PATH);

			Resource res = rr.getResource(STORE_NODE_PATH);
			if (res == null) {
				Resource parent = rr.getResource(STORE_BASE_PATH);
				Map<String, Object> props = new HashMap<>();
				props.put("jcr:primaryType", "nt:unstructured");
				props.put(PROP_HASH, hash);
				props.put(PROP_FILE_ID, fileId);
				rr.create(parent, "tags-file", props);
			} else {
				ModifiableValueMap mvm = res.adaptTo(ModifiableValueMap.class);
				if (mvm != null) {
					mvm.put(PROP_HASH, hash);
					mvm.put(PROP_FILE_ID, fileId);
				}
			}
			rr.commit();
		} catch (PersistenceException e) {
			logger.error("writeStoredTagsInfo JCR commit failed", e);
		} catch (Exception e) {
			logger.error("writeStoredTagsInfo error", e);
		}
	}

	private void ensureFolder(ResourceResolver rr, String path) throws PersistenceException {
		if (rr.getResource(path) != null) return;
		String[] parts = path.split("/");
		String current = "";
		for (String p : parts) {
			if (p == null || p.isEmpty()) continue;
			current += "/" + p;
			Resource r = rr.getResource(current);
			if (r == null) {
				String parentPath = current.substring(0, current.lastIndexOf('/'));
				if (parentPath.isEmpty()) parentPath = "/";
				Resource parent = rr.getResource(parentPath);
				if (parent == null) continue; // should not happen for /var etc.
				Map<String, Object> props = new HashMap<>();
				props.put("jcr:primaryType", "sling:Folder");
				rr.create(parent, p, props);
			}
		}
	}

	// ---------------------- Payload helpers ----------------------

	// Build output[0] with text.format json_schema that requires { "uri": "..." }
	private static JsonArray buildTextOutputWithUriSchema() {
		JsonArray outputs = new JsonArray();

		JsonObject out0 = new JsonObject();
		out0.addProperty("type", "text");

		JsonObject text = new JsonObject();
		JsonObject format = new JsonObject();
		format.addProperty("type", "json_schema");

		JsonObject jsonSchema = new JsonObject();
		jsonSchema.addProperty("name", "SearchOutput");

		JsonObject schema = new JsonObject();
		schema.addProperty("type", "object");
		schema.addProperty("additionalProperties", false);

		JsonObject props = new JsonObject();
		JsonObject uri = new JsonObject();
		uri.addProperty("type", "string");
		props.add("uri", uri);
		schema.add("properties", props);

		JsonArray req = new JsonArray();
		req.add("uri");
		schema.add("required", req);

		jsonSchema.add("schema", schema);
		jsonSchema.addProperty("strict", true);

		format.add("json_schema", jsonSchema);
		text.add("format", format);
		out0.add("text", text);

		outputs.add(out0);
		return outputs;
	}

	// System or assistant message as a simple string content
	private static JsonObject msgString(String role, String content) {
		JsonObject o = new JsonObject();
		o.addProperty("role", role);
		o.addProperty("content", content);
		return o;
	}

	// Content blocks for user messages
	private static JsonObject inputText(String txt) {
		JsonObject o = new JsonObject();
		o.addProperty("type", "input_text");
		o.addProperty("text", txt);
		return o;
	}

	private static JsonObject inputFile(String fileId) {
		JsonObject o = new JsonObject();
		o.addProperty("type", "input_file");
		o.addProperty("file_id", fileId);
		return o;
	}

	// ---------------------- HTTP call and parsing ----------------------

	private JsonObject callAzureResponses(CloseableHttpClient httpClient, String url, String apiKey, JsonObject payload) throws IOException {
		HttpPost httpPost = new HttpPost(url);
		httpPost.setHeader("Content-Type", "application/json; charset=UTF-8");
		httpPost.setHeader("api-key", apiKey);

		Gson gson = new GsonBuilder()
				.setDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT)
				.create();

		String strPayload = gson.toJson(payload);
		httpPost.setEntity(new StringEntity(strPayload, ContentType.APPLICATION_JSON));

		final JsonObject[] holder = new JsonObject[1];

		httpClient.execute(httpPost, (org.apache.http.client.ResponseHandler<Void>) response -> {
			int status = response.getStatusLine().getStatusCode();
			HttpEntity entity = response.getEntity();

			if (status == HttpStatus.SC_OK && entity != null) {
				String json = EntityUtils.toString(entity, StandardCharsets.UTF_8);
				holder[0] = JsonParser.parseString(json).getAsJsonObject();
			} else {
				EntityUtils.consumeQuietly(entity);
			}
			return null;
		});

		return holder[0];
	}

	// Prefer the convenience field output_text, else walk output[].content[].text
	private static String extractOutputTextOrAggregate(JsonObject root) {
		// output_text if present
		if (root.has("output_text") && !root.get("output_text").isJsonNull()) {
			try {
				String s = root.get("output_text").getAsString();
				if (s != null && !s.isEmpty()) return s;
			} catch (Exception ignore) { /* fall through */ }
		}
		// fallback: output[].content[].text
		if (!root.has("output") || root.get("output").isJsonNull()) return null;
		JsonElement outEl = root.get("output");
		if (!outEl.isJsonArray()) return null;
		JsonArray outArr = outEl.getAsJsonArray();
		if (outArr.size() == 0) return null;

		JsonObject first = outArr.get(0).getAsJsonObject();
		if (!first.has("content") || first.get("content").isJsonNull()) return null;

		JsonArray contentArr = first.getAsJsonArray("content");
		for (JsonElement e : contentArr) {
			if (!e.isJsonObject()) continue;
			JsonObject c = e.getAsJsonObject();
			if (c.has("text") && !c.get("text").isJsonNull()) {
				return c.get("text").getAsString();
			}
		}
		return null;
	}

	// ---------------------- Context cache (cookie + session) ----------------------

	private static String sha256Base64Url(String s) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] digest = md.digest(s.getBytes(StandardCharsets.UTF_8));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
		} catch (Exception e) {
			throw new RuntimeException("SHA-256 unavailable", e);
		}
	}

	private static String loadResponseContextId(SlingHttpServletRequest req, String promptHash) {
		Cookie cookie = getCookie(req, CTX_COOKIE);
		if (cookie != null && cookie.getValue() != null) {
			String[] parts = cookie.getValue().split(":", 2);
			if (parts.length == 2) {
				String savedHash = parts[0];
				String savedId   = parts[1];
				if (promptHash.equals(savedHash) && savedId != null && !savedId.isEmpty()) {
					return savedId;
				}
			}
		}
		Object sessHash = req.getSession().getAttribute(SESS_PROMPT_HASH);
		Object sessId   = req.getSession().getAttribute(SESS_RESPONSE_ID);
		if (promptHash.equals(sessHash) && sessId instanceof String) {
			return (String) sessId;
		}
		return null;
	}

	private static void saveResponseContextId(SlingHttpServletRequest req, SlingHttpServletResponse resp, String promptHash, String responseId) {
		String value = promptHash + ":" + responseId;
		setCookie(resp, CTX_COOKIE, value, 7 * 24 * 3600); // 7 days
		req.getSession().setAttribute(SESS_PROMPT_HASH, promptHash);
		req.getSession().setAttribute(SESS_RESPONSE_ID, responseId);
	}

	private static Cookie getCookie(SlingHttpServletRequest req, String name) {
		Cookie[] cookies = req.getCookies();
		if (cookies == null) return null;
		for (Cookie c : cookies) {
			if (name.equals(c.getName())) return c;
		}
		return null;
	}

	private static void setCookie(SlingHttpServletResponse resp, String name, String value, int maxAgeSeconds) {
		Cookie c = new Cookie(name, value);
		c.setPath("/");
		c.setHttpOnly(true);
		c.setSecure(true);
		c.setMaxAge(maxAgeSeconds);
		resp.addCookie(c);
	}

	private static void respondJson(SlingHttpServletResponse resp, JsonObject returnObject) throws IOException {
		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.getWriter().write(returnObject.toString());
	}
}
