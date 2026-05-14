package com.nbc.ubd.caf.core.servlets;

import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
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
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to start a job to recursively go down a folder's tree, updating child metadata. Must be in the local administrators group.",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/propagate-folder-metadata", methods = HttpConstants.METHOD_GET)
public class JobForFolderPropagationsServlet extends SlingSafeMethodsServlet {

	@Reference
	private transient JobManager jobManager;

	@Reference
	private transient RunModesConfig runModesConfig;

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doGet(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doGet() of {}", this.getClass().toString());

		JsonObject returnObject = new JsonObject();

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

			final String msgAttribute = CAFConstants.MSG;
			String rootFolder = req.getParameter(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH);

			Map<String, Object> message = new HashMap<>();
			message.put(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH, rootFolder);

			jobManager.addJob(CAFConstants.TOPIC_FOLDER_METADATA_PROPAGATION, message);

			logger.debug("folder propagation job started for {}", rootFolder);

			returnObject.addProperty(msgAttribute, "success");
		}

		// return
		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.getWriter().write(returnObject.toString());

		logger.debug("End of doGet() {} servlet {}", this.getClass(), returnObject);
	}
}