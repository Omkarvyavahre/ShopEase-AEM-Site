package com.nbc.ubd.caf.core.services.impl;

import com.adobe.granite.crypto.CryptoException;
import com.adobe.granite.crypto.CryptoSupport;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.CollectionsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionModel;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionsModel;
import com.nbc.ubd.caf.core.pojos.AzureUserModel;
import com.nbc.ubd.caf.core.pojos.ValidatedCollection;
import com.nbc.ubd.caf.core.services.UserCollectionService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ModifiableValueMap;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.jcr.base.util.AccessControlUtil;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Component(service = UserCollectionService.class, immediate = true, property = {
		Constants.SERVICE_DESCRIPTION + "=User Collection Service" })
public class UserCollectionServiceImpl implements UserCollectionService {

	@Reference
	private transient AzureFunctionsConfig azureFunctionsConfig;

	@Reference
	private transient CollectionsConfig collectionsConfig;

	@Reference
	private transient CryptoSupport cryptoSupport;

	private static final String IMAGE_LIST_PROP = "imageList";

	private static final String SLASH_CONSTANT = "/";

	private static final String PROFILE = "/profile";

	private static final String COLLECTION_COUNT = "collectionCount";

	Resource res;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	public String getCurrentuserPath(Session session) {
		UserManager userManager;
		String userPath = null;
		try {
			userManager = AccessControlUtil.getUserManager(session);
			if (session != null) {
				final User currentUser = (User) userManager.getAuthorizable(session.getUserID());
				userPath = currentUser.getPath();
				logger.info("CurrentUser and path {} {}", currentUser, userPath);
			}
		} catch (RepositoryException e) {
			logger.error("Exception occurred in getCurrentuserPath{}", ExceptionUtils.getStackTrace(e));
		}
		return userPath;
	}

	@Override
	public AzureUserCollectionsModel getUserCollections(String email, SlingHttpServletRequest request, SlingHttpServletResponse httpServletResponse) {

		AzureUserCollectionsModel model = new AzureUserCollectionsModel();

		boolean retrievedFromCookie = false;

		try {
			if (collectionsConfig.isCookies_enabled()) {
				// use encrypted cookie value if exists
				String cookieVal = CAFUtils.CookieUtils.GetDecryptedCookieValue(CAFConstants.USER_COLLECTIONS_COOKIE_NAME, request, cryptoSupport);
				if (StringUtils.isNotEmpty(cookieVal)) {
					model = new Gson().fromJson(cookieVal, AzureUserCollectionsModel.class);

					retrievedFromCookie = true;
				}
			}
			else {
				CAFUtils.CookieUtils.DeleteCookie(CAFConstants.USER_COLLECTIONS_COOKIE_NAME, request, httpServletResponse);
			}
		} catch (CryptoException | JsonSyntaxException e) {
			logger.warn("error getting cookie value for user preferences. Deleting cookie. Message: {}", e.getMessage());
			CAFUtils.CookieUtils.DeleteCookie(CAFConstants.USER_COLLECTIONS_COOKIE_NAME, request, httpServletResponse);
		}

		if (!retrievedFromCookie) {

			// check and do migrations from AEM to Azure
			if (azureFunctionsConfig.isDo_collections_migrations()) {
				migrateCollections(request.getResourceResolver().adaptTo(Session.class), request, httpServletResponse);
			}

			AtomicReference<AzureUserCollectionsModel> collections = new AtomicReference<>(new AzureUserCollectionsModel());

			JsonObject returnObject = new JsonObject();
			final String msgAttribute = CAFConstants.MSG;

			if (StringUtils.isEmpty(email)) {
				email = CAFUtils.getUserIdAsEmailOrIdFromProfile(request.getResourceResolver().adaptTo(Session.class));
			}

			if (StringUtils.isNotEmpty(email)) {
				try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
					final String azureGetCollectionsUrl = azureFunctionsConfig.getAzure_base_url() + CAFConstants.AZURE_URI_GET_COLLECTIONS;
					final String azureCode = azureFunctionsConfig.getAzure_key();
					final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

					URIBuilder builder = new URIBuilder(azureGetCollectionsUrl);
					builder.setParameter("i", email).setParameter("h", request.getServerName());

					HttpGet httpGet = new HttpGet(builder.build());
					httpGet.setHeader("Accept", CAFConstants.APPLICATION_JSON);
					httpGet.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
					httpGet.setHeader(azureKeyHeader, azureCode);

					httpClient.execute(httpGet, response -> {
						if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {

							BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
							collections.set(new Gson().fromJson(reader, AzureUserCollectionsModel.class));

							returnObject.addProperty(msgAttribute, "success");
						} else {
							String reason = response.getStatusLine().getReasonPhrase();
							returnObject.addProperty(msgAttribute, reason);
							logger.error("error from Azure get collections api: " + reason);
						}
						return response;
					});
				} catch (IOException | RuntimeException | URISyntaxException e) {
					String msg = "An error occurred getting user collections from Azure";
					logger.error(msg, e);
					returnObject.addProperty(msgAttribute, msg);
				}
			}

			model = collections.get();

			// save to cookie, encrypted
			try {
				if (collectionsConfig.isCookies_enabled()) {
					CAFUtils.CookieUtils.CreateEncryptedCookie(CAFConstants.USER_COLLECTIONS_COOKIE_NAME, new Gson().toJson(model, AzureUserCollectionsModel.class), httpServletResponse, cryptoSupport);
				}
			} catch (CryptoException | JsonSyntaxException e) {
				logger.error("error saving user collections cookie", e);
			}
		}

		validateCollectionsAssetsAndGetTotalBytes(model, request);

		return model;
	}

	private void validateCollectionsAssetsAndGetTotalBytes(AzureUserCollectionsModel collectionsModel, SlingHttpServletRequest request) {

		// validate asset paths and update file sizes
		Collection<AzureUserCollectionModel> collections = new ArrayList<>();

		for (AzureUserCollectionModel collection : collectionsModel.getCollections()) {
			Collection<String> assetPaths = collection.getAssetPaths();

			if (null != assetPaths && !assetPaths.isEmpty()) {

				ValidatedCollection validatedCollection = CAFUtils.validateAssetsAndGetTotalBytes(assetPaths, request.getResourceResolver());
				collection.setAssetPaths(validatedCollection.getValidAssetPaths());
				collection.setTotalBytes(validatedCollection.getTotalBytes());
				collection.setFormattedSize(CAFUtils.formatFileSize(collection.getTotalBytes()));
			}
			collections.add(collection);
		}

		collectionsModel.setCollections(collections);
	}

	@Override
	public AzureUserCollectionsModel createNewCollection(AzureUserCollectionsModel collectionsModel, String collectionName, Collection<String> assetPaths, SlingHttpServletRequest req, SlingHttpServletResponse resp) {
		List<AzureUserCollectionModel> collections = new ArrayList<>();
		AzureUserCollectionModel collection = new AzureUserCollectionModel();
		collection.setCollectionName(collectionName);

		// validate and update
		ValidatedCollection validatedCollection = CAFUtils.validateAssetsAndGetTotalBytes(assetPaths, req.getResourceResolver());
		collection.setAssetPaths(validatedCollection.getValidAssetPaths());
		collection.setTotalBytes(validatedCollection.getTotalBytes());
		collection.setFormattedSize(CAFUtils.formatFileSize(collection.getTotalBytes()));

		collections.add(collection);
		collectionsModel.setCollections(collections);

		collectionsModel = upsertUserCollections(CAFConstants.AZURE_COLLECTIONS_ACTION.CREATE_COLLECTION, collectionsModel, resp);

		return collectionsModel;
	}

	private void migrateCollections(Session session, SlingHttpServletRequest req, SlingHttpServletResponse resp) {
		String userCollectionsNodePath = getCurrentuserPath(session) + PROFILE;
		Node userCollectionNode = null;

		try {
			if (session.nodeExists(userCollectionsNodePath)) {
				userCollectionNode = session.getNode(userCollectionsNodePath);
				if (null != userCollectionNode) {
					if (userCollectionNode.hasNodes()) {

						AzureUserCollectionsModel collectionsModel = new AzureUserCollectionsModel();
						AzureUserModel userModel = new AzureUserModel();
						userModel.setEmail(CAFUtils.getUserIdAsEmailOrIdFromProfile(session));
						collectionsModel.setUser(userModel);
						collectionsModel.setHost(req.getServerName());

						NodeIterator iterator = userCollectionNode.getNodes();
						while (iterator.hasNext()) {
							Node collectionNode = iterator.nextNode();
							if (null != collectionNode && collectionNode.hasProperty(IMAGE_LIST_PROP)) {

								String collectionName = collectionNode.getName();
								Value[] valAssetPaths = collectionNode.getProperty(IMAGE_LIST_PROP).getValues();
								List<String> assetPaths = new ArrayList<>();
								if (null != valAssetPaths && valAssetPaths.length > 0) {
									for (Value value : valAssetPaths) {
										assetPaths.add(value.getString());
									}
								}

								assert collectionsModel != null;
								collectionsModel = createNewCollection(collectionsModel, collectionName, assetPaths, req, resp);

								// verify and delete node
								if (null != collectionsModel) {

									Collection<AzureUserCollectionModel> collections = collectionsModel.getCollections();
									if (null != collections && collections.size() > 0) {

										// find current collection
										for (AzureUserCollectionModel collection : collections) {
											if (collection.getCollectionName().equals(collectionName)) {

												Collection<String> _assetPaths = collection.getAssetPaths();
												if (null != _assetPaths && _assetPaths.size() == assetPaths.size()) {

													// verified. delete node
													collectionNode.remove();
													session.refresh(true);
													session.save();
												}

												break;
											}
										}
									}
								}
							}
						}
					}
				}
			}

		} catch (RepositoryException e) {
			logger.error("Exception occurred in getUserCollectionListNode{}", ExceptionUtils.getStackTrace(e));
		}
	}

	@Override
	public AzureUserCollectionsModel upsertUserCollections(CAFConstants.AZURE_COLLECTIONS_ACTION action, AzureUserCollectionsModel collections, SlingHttpServletResponse originalResponse) {
		AtomicReference<AzureUserCollectionsModel> returnedCollections = new AtomicReference<>(new AzureUserCollectionsModel());

		JsonObject returnObject = new JsonObject();
		final String msgAttribute = CAFConstants.MSG;

		try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
			String azureUrl = azureFunctionsConfig.getAzure_base_url();

			switch (action) {
				case CREATE_COLLECTION:
					azureUrl += CAFConstants.AZURE_URI_CREATE_COLLECTION;
					break;
				case DELETE_COLLECTION:
					azureUrl += CAFConstants.AZURE_URI_DELETE_COLLECTIONS;
					break;
				case ADD_ASSETS:
					azureUrl += CAFConstants.AZURE_URI_ADD_ASSETS;
					break;
				case REMOVE_ASSETS:
					azureUrl += CAFConstants.AZURE_URI_REMOVE_ASSETS;
					break;
				default:
					break;
			}

			final String azureCode = azureFunctionsConfig.getAzure_key();
			final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

			HttpPost httpPost = new HttpPost(azureUrl);

			final StringEntity entity = new StringEntity(new Gson().toJson(collections));
			httpPost.setEntity(entity);

			httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
			httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
			httpPost.setHeader(azureKeyHeader, azureCode);

			httpClient.execute(httpPost, response -> {
				if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {

					BufferedReader reader = new BufferedReader(new InputStreamReader(response.getEntity().getContent(), StandardCharsets.UTF_8));
					returnedCollections.set(new Gson().fromJson(reader, AzureUserCollectionsModel.class));

					returnObject.addProperty(msgAttribute, "success");

				} else {
					String reason = response.getStatusLine().getReasonPhrase();
					returnObject.addProperty(msgAttribute, reason);
					logger.error("error from Azure collections api " + action + ": " + reason);
				}
				return response;
			});
		} catch (IOException | RuntimeException e) {
			String msg = "An error occurred posting to azure collections api " + action;
			logger.error(msg, e);
			returnObject.addProperty(msgAttribute, msg);
		}

		AzureUserCollectionsModel finalModel = returnedCollections.get();

		// save to cookie, encrypted
		if (collectionsConfig.isCookies_enabled()) {
			try {
				CAFUtils.CookieUtils.CreateEncryptedCookie(CAFConstants.USER_COLLECTIONS_COOKIE_NAME, new Gson().toJson(finalModel, AzureUserCollectionsModel.class), originalResponse, cryptoSupport);
			} catch (CryptoException | JsonSyntaxException e) {
				logger.error("error saving user collections cookie", e);
			}
		}

		return finalModel;
	}


	@Override
	public Node getMultiCollectionListNode(SlingHttpServletRequest req, Session session, String collectionName) {

		String userPath = getCurrentuserPath(session);
		Node userCollectionNode = null;
		try {
			if (StringUtils.isNotBlank(userPath) && session.getNode(userPath + PROFILE) != null) {
				String asCollectionListNode = userPath + PROFILE + SLASH_CONSTANT + collectionName;
				if (session.nodeExists(asCollectionListNode)) {
					res = getCollectionResource(req, asCollectionListNode);
					userCollectionNode = session.getNode(asCollectionListNode) != null
							? session.getNode(asCollectionListNode)
							: null;
				}
			}
		} catch (RepositoryException e) {
			logger.error("Exception occurred in getUserCollectionListNode{}", ExceptionUtils.getStackTrace(e));
		}

		return userCollectionNode;
	}

	@Override
	public JsonObject addImageListProperty(Session session, String[] assetPaths, JsonObject userCollectionJSONResp,
										   final Node collectionListNode) throws RepositoryException {
		collectionListNode.setProperty(IMAGE_LIST_PROP, assetPaths);
		userCollectionJSONResp.addProperty("assetAdded", true);
		userCollectionJSONResp.addProperty(COLLECTION_COUNT, assetPaths.length);
		session.refresh(true);
		session.save();
		logger.info("Adding ascollectionlist node {}", (Object) assetPaths);
		return userCollectionJSONResp;
	}

	@Override
	public JsonObject retrieveUserMultiCollectionList(SlingHttpServletRequest req, Session session,
													  String collectionName) {
		JsonObject userCollectionJSONListResp = new JsonObject();
		ModifiableValueMap valueMap = getCollectionResource(req,
				getCurrentuserPath(session) + PROFILE + SLASH_CONSTANT + collectionName)
				.adaptTo(ModifiableValueMap.class);
		JsonArray userCollectionImagesJsonArray = getCollectionImagesJsonArray(valueMap);
		userCollectionJSONListResp.add(IMAGE_LIST_PROP, userCollectionImagesJsonArray);
		userCollectionJSONListResp.addProperty(COLLECTION_COUNT, userCollectionImagesJsonArray.size());
		logger.info("Retrieving Image List  {}", userCollectionImagesJsonArray);
		return userCollectionJSONListResp;
	}

	private static <T> List<T> castList(Class<? extends T> clazz, JsonArray c) {
		List<T> r = new ArrayList<T>(c.size());
		for (Object o : c)
			r.add(clazz.cast(o));
		return r;
	}

	private Resource getCollectionResource(SlingHttpServletRequest req, String asCollectionListNode) {
		return req.getResourceResolver().getResource(asCollectionListNode);
	}

	private JsonArray getCollectionImagesJsonArray(ModifiableValueMap valueMap) {
		JsonArray userCollectionImagesJsonArray = new JsonArray();
		for (String key : valueMap.keySet()) {
			if (key.equalsIgnoreCase(IMAGE_LIST_PROP)) {
				String[] value = valueMap.get(key, String[].class);
				userCollectionImagesJsonArray = new Gson().toJsonTree(value).getAsJsonArray();
			}
		}
		return userCollectionImagesJsonArray;
	}

}
