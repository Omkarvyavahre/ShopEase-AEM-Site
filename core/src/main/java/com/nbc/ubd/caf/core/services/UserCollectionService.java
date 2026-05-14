package com.nbc.ubd.caf.core.services;

import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionsModel;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.util.Collection;

public interface UserCollectionService {

	String getCurrentuserPath(Session session);

	Node getMultiCollectionListNode(SlingHttpServletRequest req, Session session, String collectionName);

	JsonObject addImageListProperty(Session session, String[] assetPaths, JsonObject userCollectionJSONResp,
									final Node collectionListNode) throws RepositoryException;

	JsonObject retrieveUserMultiCollectionList(SlingHttpServletRequest req, Session session, String collectionName);

	AzureUserCollectionsModel getUserCollections(String email, SlingHttpServletRequest request, SlingHttpServletResponse httpServletResponse);

	AzureUserCollectionsModel upsertUserCollections(CAFConstants.AZURE_COLLECTIONS_ACTION action, AzureUserCollectionsModel collections, SlingHttpServletResponse response);

	AzureUserCollectionsModel createNewCollection(AzureUserCollectionsModel collectionsModel, String collectionName, Collection<String> assetPaths, SlingHttpServletRequest req, SlingHttpServletResponse resp);

}
