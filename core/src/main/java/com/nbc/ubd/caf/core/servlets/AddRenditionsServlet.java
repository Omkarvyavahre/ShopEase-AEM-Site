package com.nbc.ubd.caf.core.servlets;

import com.adobe.granite.activitystreams.JsonConstants;
import com.day.cq.commons.ImageResource;
import com.day.cq.commons.servlets.AbstractCommandServlet;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureRenditions.AzureRenditionModel;
import com.nbc.ubd.caf.core.pojos.AzureRenditions.AzureRenditionsModel;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to add renditions from external sources",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/add-renditions", methods = HttpConstants.METHOD_POST)
public class AddRenditionsServlet extends SlingAllMethodsServlet {

	@Reference
	private transient RunModesConfig runModesConfig;

	@Reference
	private transient JobManager jobManager;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
			logger.trace("Inside doPost() of {}", this.getClass());

			resp.setContentType(CAFConstants.APPLICATION_JSON);
			resp.setCharacterEncoding(StandardCharsets.UTF_8.name());

			JsonObject returnObject = new JsonObject();

			Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
			JsonObject obj = reqInput.getLeft();
			if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
				return;
			}

			AzureRenditionsModel renditions = new Gson().fromJson(obj, AzureRenditionsModel.class);

			if (null != renditions && null != renditions.getRenditions()) {

				for (AzureRenditionModel rendition : renditions.getRenditions()) {
					String path = rendition.getAssetPath();
					String url = rendition.getSasUrl();

					if (!StringUtils.isEmpty(path) && !StringUtils.isEmpty(url)) {

						String mimeType = rendition.getMimeType();
						if (StringUtils.isEmpty(mimeType)) {
							mimeType = "application/pdf";
						}

						long width = rendition.getWidth();
						long height = rendition.getHeight();

						String extensionWithDot = rendition.getRenditionExtension();
						if (StringUtils.isEmpty(extensionWithDot)) {
							extensionWithDot = "." + StringUtils.substringAfterLast(rendition.getRenditionFileName(), ".").toLowerCase();
						} else {
							if (!extensionWithDot.startsWith(CAFConstants.DOT)) {
								extensionWithDot = CAFConstants.DOT + extensionWithDot.toLowerCase();
							}
						}

						// create job
						Map<String, Object> message = new HashMap<>();
						message.put(AbstractCommandServlet.PATH_PARAM, path);
						message.put(JsonConstants.PROPERTY_URL, url);
						message.put(CAFConstants.MIME_TYPE, mimeType);
						message.put(ImageResource.PN_WIDTH, width);
						message.put(ImageResource.PN_HEIGHT, height);
						message.put(CAFConstants.EXTENSION, extensionWithDot);

						jobManager.addJob(CAFConstants.TOPIC_RENDITION_JOB, message);
					}
				}
			}

			// return
			resp.getWriter().write(returnObject.toString());

			logger.trace("End of doPost() {} servlet", this.getClass());

		}
	}
}