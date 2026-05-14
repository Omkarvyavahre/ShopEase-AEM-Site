package com.nbc.ubd.caf.core.servlets;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.WatermarkInfo;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to get Asset Metadata for Watermarking. Must be in the local administrators group.",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/get-watermarking-data", methods = HttpConstants.METHOD_POST)
public class WatermarkGetAssetsMetadataServlet extends SlingAllMethodsServlet {

	@Reference
	private transient ResourceResolverFactory resolverFactory;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private static final String ASSETS_KEY_NAME = "assets";

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {

		logger.trace("Inside doPost() of {}", this.getClass());

		/* sample "assets" json input
			{
				"userid": "test@test.com",
				"assets": [{
						"path": "/content/dam/caf/en/sample1.pptx"
					},
					{
						"path": "/content/dam/caf/en/sample2.pptx"
					}
				]
			}
		 */

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

		JsonArray returnArray = new JsonArray();

		Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
		JsonObject obj = reqInput.getLeft();
		if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
			return;
		}

		if (null == obj || !obj.has(ASSETS_KEY_NAME) || !obj.has(CAFConstants.USER_ID)) {
			logger.warn("cannot get assets or email address objects from input. halting.");
		} else {
			String userid = "";
			JsonElement userIdObj = obj.get(CAFConstants.USER_ID);
			if (null != userIdObj && !userIdObj.isJsonNull()) {
				userid = userIdObj.getAsString();
			}

			JsonArray assetElements = (JsonArray) obj.get(ASSETS_KEY_NAME);
			if (null != assetElements && !assetElements.isEmpty()) {
				List<String> assetPaths = new ArrayList<>();

				for (JsonElement assetPathElement : assetElements) {
					JsonObject objAssetPath = assetPathElement.getAsJsonObject();
					String path = objAssetPath.get("path").getAsString();

					assetPaths.add(URLDecoder.decode(path, StandardCharsets.UTF_8.name()));
				}

				try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
					UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);
					if (null != serviceUserManager) {
						User user = (User) serviceUserManager.getAuthorizable(userid);
						if (null != user) {

							// check download rights
							List<String> allowedDownloadPaths = CAFUtils.validateAccessToDownloadMultipleAssets(assetPaths, user, serviceUserManager, serviceResourceResolver);

							// check watermarking
							List<WatermarkInfo> watermarkInfos = CAFUtils.Watermarking.getWatermarkingAndRestrictionsInfoInBatch(assetPaths, user, serviceUserManager, serviceResourceResolver);

							// populate return array
							if (!allowedDownloadPaths.isEmpty() && !watermarkInfos.isEmpty()) {

								for (WatermarkInfo watermarkInfo : watermarkInfos) {
									if (allowedDownloadPaths.contains(watermarkInfo.getAssetPath())) {
										returnArray.add(new Gson().toJsonTree(watermarkInfo));
									} else {
										logger.warn("skipping asset. user {} not allowed to download asset with path {}", userid, watermarkInfo.getAssetPath());
									}
								}
							}
						}
					}
				} catch (RepositoryException e) {
					logger.error("error", e);
				}
			}
		}

		JsonObject returnObject = new JsonObject();
		returnObject.add("assets", returnArray);

		resp.getWriter().write(returnObject.toString());

	}

}