package com.nbc.ubd.caf.core.servlets;

import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.day.cq.wcm.api.Page;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.SearchResultsMetadataRequest.SearchResultsExtendedMetadataItem;
import com.nbc.ubd.caf.core.pojos.SearchResultsMetadataRequest.SearchResultsMetadataRequestModel;
import com.nbc.ubd.caf.core.pojos.WatermarkInfo;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Locale;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to get extended search results data",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/extendedresultsmetadata", methods = HttpConstants.METHOD_POST)
public class GetExtendedSearchResultsMetadata extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doPost() of {}", this.getClass());

		final String msgAttribute = CAFConstants.MSG;

		/* sample "results" json input
			{
				"results": [{
						"path": "/content/dam/caf/en/sample1.pptx",
						"restrictions": [ "caf-tags:restrictions/legal-restrictions/marketing-use-only-not-approved-for-merch" ]
					}
				]
			}
		 */
		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

		JsonObject returnObject = new JsonObject();
		Gson gson = new Gson();

		Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
		JsonObject obj = reqInput.getLeft();
		if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
			return;
		}

		// confirm that the user has access to download the asset, and whether watermarking is required
		SearchResultsMetadataRequestModel resultsRequest = gson.fromJson(obj, SearchResultsMetadataRequestModel.class);

		if (null != resultsRequest && null != resultsRequest.getResults()) {

			Collection<SearchResultsExtendedMetadataItem> results = resultsRequest.getResults();
			if (!results.isEmpty()) {

				// need an administrative resolver to check group membership
				try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

					ResourceResolver userResourceResolver = req.getResourceResolver();
					UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);
					User user = userResourceResolver.adaptTo(User.class);
					if (null != user) {
						String userId = user.getID();

						// get all restrictions tags
						TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
						Resource restrictionsParentTag = serviceResourceResolver.getResource(CAFConstants.CAF_TAGS_ROOT + "/restrictions");
						assert tagManager != null;
						Tag[] restrictionTags = tagManager.getTags(restrictionsParentTag);

						// get locale
						Locale locale = null;
						Resource resource = userResourceResolver.getResource("/");
						if (resource != null) {
							Page targetPage = resource.adaptTo(Page.class);
							if (targetPage != null) {
								locale = targetPage.getLanguage(true);
							}
						}

						if (null != userId && null != serviceUserManager) {

							for (SearchResultsExtendedMetadataItem result : results) {

								// determine watermark status
								WatermarkInfo watermarkInfo = CAFUtils.Watermarking.getWatermarkingInfoForSingleAsset(result.getPath(), user, serviceUserManager, serviceResourceResolver);
								result.setWatermark_required(watermarkInfo.isWatermarkRequired());

								// apply labels for restrictions
								Collection<String> restrictions = new ArrayList<>();
								for (String resultRestrictionPath : result.getRestrictions()) {
									for (Tag restrictionTag : restrictionTags) {
										if (restrictionTag.getPath().equals(resultRestrictionPath)) {
											restrictions.add(resultRestrictionPath + "|" + restrictionTag.getTitle(locale));
											break;
										}
									}
								}

								result.setRestrictions(restrictions);
							}

							returnObject.add("results", gson.toJsonTree(results));
						}
					}
				} catch (RepositoryException e) {
					logger.error("error", e);
				}
			}
		}

		// return
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {} servlet", this.getClass());

	}

}