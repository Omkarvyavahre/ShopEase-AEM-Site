package com.nbc.ubd.caf.core.servlets;

import com.day.cq.dam.api.Asset;
import com.day.cq.dam.api.Rendition;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AssetPathsModel;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to get assets metadata by paths",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/get-assets-metadata", methods = HttpConstants.METHOD_POST)
public class GetAssetsMetadata extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass());

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

		//final String msgAttribute = CAFConstants.MSG;

		/* sample "results" json input
			{
				"assetPaths": [{
						"path": "/content/dam/caf/en/sample1.pptx"
					}
				]
			}
		 */

		JsonObject returnObject = new JsonObject();
		Gson gson = new Gson();

		Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
		JsonObject obj = reqInput.getLeft();
        if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
			return;
		}

        // confirm that the user has access to download the asset, and whether watermarking is required
        AssetPathsModel assetPathsModel = gson.fromJson(obj, AssetPathsModel.class);

        if (null != assetPathsModel && null != assetPathsModel.getAssetPaths()) {

            Collection<String> assetPaths = assetPathsModel.getAssetPaths();
            if (!assetPaths.isEmpty()) {

                JsonArray files = new JsonArray();
                long totalBytes = 0;

                for (String assetPath : assetPaths) {
                    Resource resource = req.getResourceResolver().getResource(assetPath);
                    if (null != resource) {
                        Asset asset = resource.adaptTo(Asset.class);
                        if (null != asset) {

                            JsonObject metadata = CAFUtils.getPrimaryAssetMetadata(asset);
                            if (null != metadata) {
                                files.add(metadata);
                            }

                            Rendition rendition = asset.getOriginal();
                            if (null != rendition) {
                                totalBytes += rendition.getSize();
                            }
                        }
                    }
                }

                if (!files.isEmpty()) {
                    returnObject.add("files", files);
                }
                returnObject.addProperty("totalFileSize", totalBytes);
            }
        }

        // return
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {} servlet", this.getClass());

	}
}
