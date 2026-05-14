package com.nbc.ubd.caf.core.servlets;

import com.day.cq.dam.api.Asset;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionModel;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionsModel;
import com.nbc.ubd.caf.core.pojos.ValidatedCollection;
import com.nbc.ubd.caf.core.services.UserCollectionService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Session;
import javax.servlet.Servlet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC User Multi Collection List Servlet",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/user-multi-collection-list", methods = { HttpConstants.METHOD_POST })
public class ASCMultiCollectionServlet extends SlingAllMethodsServlet {

	@Reference
	private transient UserCollectionService userCollectionService;

	private static final long serialVersionUID = 1L;

	private static final String IMAGE_LIST_PROP = "imageList";

	private static final String COLLECTION_COUNT = "collectionCount";

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of ASCUserCollectionList");

		final Session session = req.getResourceResolver().adaptTo(Session.class);

		String collectionName = req.getParameter(CAFConstants.COLLECTION_NAME);
		String addRemoveAssetAction = req.getParameter("addRemoveAssetAction");
		String[] assetPaths = req.getParameterValues("assetPath");
		JsonObject userCollectionJSONResp = new JsonObject();

		if (StringUtils.isNotBlank(collectionName) && StringUtils.isNotBlank(addRemoveAssetAction)) {

			String id = CAFUtils.getUserIdAsEmailOrIdFromProfile(session);

			// get user collections from azure here. then take action
			AzureUserCollectionsModel collectionsModel = userCollectionService.getUserCollections(id, req, resp);
			boolean collectionExists = false;

			for (AzureUserCollectionModel collection : collectionsModel.getCollections()) {
				if (collection.getCollectionName().equalsIgnoreCase(collectionName)) {
					collectionExists = true;
					break;
				}
			}

			// determine if collection exists already
			switch (addRemoveAssetAction) {
				case CAFConstants.ADD_TO_USER_COLLECTIONS_ID:

					boolean tooLarge = false;
					long totalBytes = 0;
					long maxBytes = 10L * 1024 * 1024 * 1024;

					if (!collectionExists) {
						totalBytes = getTotalBytes(Arrays.asList(assetPaths), req.getResourceResolver());

						if (totalBytes > maxBytes) {
							tooLarge = true;
						}
						else {
							// set asset paths as new collection in list of collections
							userCollectionService.createNewCollection(collectionsModel, collectionName, Arrays.asList(assetPaths), req, resp);
						}
					} else {
						boolean hasAnyChangesOverall = false;

						// add assets to existing collection
						for (AzureUserCollectionModel collection : collectionsModel.getCollections()) {
							if (collection.getCollectionName().equalsIgnoreCase(collectionName)) {
								boolean hasChanges = false;
								Collection<String> _assetPaths = collection.getAssetPaths();

								for (String assetPath : assetPaths) {
									boolean assetInAlready = false;

									for (String _assetPath : _assetPaths) {
										if (assetPath.equalsIgnoreCase(_assetPath)) {
											assetInAlready = true;
											break;
										}
									}

									if (!assetInAlready) {
										_assetPaths.add(assetPath);
										hasChanges = true;
									}
								}

								if (hasChanges) {

									hasAnyChangesOverall = true;
									totalBytes = getTotalBytes(_assetPaths, req.getResourceResolver());

									if (totalBytes > maxBytes) {
										tooLarge = true;
									} else {
										// validate and update
										ValidatedCollection validatedCollection = CAFUtils.validateAssetsAndGetTotalBytes(_assetPaths, req.getResourceResolver());
										collection.setAssetPaths(validatedCollection.getValidAssetPaths());
										collection.setTotalBytes(validatedCollection.getTotalBytes());
										collection.setFormattedSize(CAFUtils.formatFileSize(collection.getTotalBytes()));
									}
								}
							}
						}

						if (!tooLarge && hasAnyChangesOverall) {
							// update the collection
							userCollectionService.upsertUserCollections(CAFConstants.AZURE_COLLECTIONS_ACTION.ADD_ASSETS, collectionsModel, resp);

							userCollectionJSONResp.addProperty("assetAdded", true);
							userCollectionJSONResp.addProperty(COLLECTION_COUNT, assetPaths.length);
						}
					}

					if (tooLarge) {
						userCollectionJSONResp.addProperty("max-bytes-exceeded", totalBytes);
					}

					break;

				case CAFConstants.REMOVE_FROM_USER_COLLECTIONS_ID:

					// remove assets from collection. send only the assets to be removed
					AzureUserCollectionsModel _tempModel = new AzureUserCollectionsModel();
					_tempModel.setUser(collectionsModel.getUser());
					_tempModel.setHost(collectionsModel.getHost());
					List<AzureUserCollectionModel> collectionsToDeleteFrom = new ArrayList<>();

					for (AzureUserCollectionModel collection : collectionsModel.getCollections()) {
						if (collection.getCollectionName().equalsIgnoreCase(collectionName)) {
							boolean collectionHasChanges = false;
							List<String> newAssetPaths = new ArrayList<>();

							for (String assetPath : assetPaths) {
								newAssetPaths.add(assetPath);
								collectionHasChanges = true;
							}

							if (collectionHasChanges) {

								// validate and update
								ValidatedCollection validatedCollection = CAFUtils.validateAssetsAndGetTotalBytes(newAssetPaths, req.getResourceResolver());
								collection.setAssetPaths(validatedCollection.getValidAssetPaths());
								collection.setTotalBytes(validatedCollection.getTotalBytes());
								collection.setFormattedSize(CAFUtils.formatFileSize(collection.getTotalBytes()));

								collectionsToDeleteFrom.add(collection);
							}
						}
					}

					_tempModel.setCollections(collectionsToDeleteFrom);

					// update the collection
					userCollectionService.upsertUserCollections(CAFConstants.AZURE_COLLECTIONS_ACTION.REMOVE_ASSETS, _tempModel, resp);

					break;

				case CAFConstants.DELETE_USER_COLLECTION:
					boolean hasChanges = false;
					List<AzureUserCollectionModel> collectionsToDelete = new ArrayList<>();

					for (AzureUserCollectionModel collection : collectionsModel.getCollections()) {
						if (collection.getCollectionName().equalsIgnoreCase(collectionName)) {
							if (collection.getCollectionName().equalsIgnoreCase(collectionName)) {
								collectionsToDelete.add(collection);
								hasChanges = true;
							}
						}
					}

					if (hasChanges) {
						collectionsModel.setCollections(collectionsToDelete);

						// delete the collection
						userCollectionService.upsertUserCollections(CAFConstants.AZURE_COLLECTIONS_ACTION.DELETE_COLLECTION, collectionsModel, resp);
					}

					break;

				default:
					break;
			}

		}

		logger.trace("End of doPost() ASCMultiCollectionServlet servlet {}", userCollectionJSONResp);

		// return
		resp.setStatus(SlingHttpServletResponse.SC_OK);
		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.getWriter().write(userCollectionJSONResp.toString());
	}

	private long getTotalBytes(Collection<String> assetPaths, ResourceResolver userResourceResolver) {
		// need an administrative resolver to check group membership

		long totalBytes = 0;
		for (String assetPath : assetPaths) {
			Resource resource = userResourceResolver.getResource(assetPath);
			if (null != resource) {
				Asset asset = resource.adaptTo(Asset.class);
				if (null != asset) {
					totalBytes += asset.getOriginal().getSize();
				}
			}
		}

		return totalBytes;
	}

}