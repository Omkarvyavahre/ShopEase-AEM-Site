package com.nbc.ubd.caf.core.servlets;

import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagConstants;
import com.day.cq.tagging.TagManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to get Tags.",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/caf-tags", methods = HttpConstants.METHOD_POST)
public class ASCTagServlet extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private static final String TAGS_PROP = TagConstants.PN_TAGS;

	private static final String AUTOMATIC_MODE = "automatic";


	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {
		logger.trace("Inside ASCTagServlet");

		String mode = req.getParameter("mode");
		String tagBasePath = req.getParameter("cafTagBasePath");
		String componentPath = req.getParameter("componentPath");
		logger.info("Component Path {}", componentPath);

		JsonObject tagJsonObject = new JsonObject();
		JsonArray tagJsonArray = new JsonArray();

		Resource res = null;
		Session session = null;

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

			if (mode.equalsIgnoreCase(AUTOMATIC_MODE) && StringUtils.isNotBlank(tagBasePath)) {

				session = serviceResourceResolver.adaptTo(Session.class);

				TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
				Tag namespace = tagManager.resolve(tagBasePath);
				if (namespace == null) {
					logger.error("Unable to resolve [ {} ] to a Tag namespace", namespace);
				} else {
					logger.info("Namespace not null -- Inside else");
					final Iterator<Tag> CAFTags = namespace.listChildren();
					res = serviceResourceResolver.getResource(componentPath);
					Node node = res.adaptTo(Node.class);
					ValueMap properties = res.getValueMap();
					Tag tag = null;
					session.refresh(true);
					if (properties.containsKey(TAGS_PROP)) {
						logger.info("TAGS_PROP exist");
						Property nodeProp = session.getNode(componentPath).getProperty(TAGS_PROP);
						while (CAFTags.hasNext()) {
							tag = CAFTags.next();
							tagJsonArray.add(tag.getTagID());
						}
						nodeProp.setValue(new Gson().fromJson(tagJsonArray, String[].class));
						logger.info("Updating Tags Property {}", node.getProperties(TAGS_PROP).toString());
					} else {
						logger.info("TAGS_PROP doesn't exist");
						tagJsonArray = new JsonArray();
						if (node != null && !node.hasProperty(TAGS_PROP)) {
							while (CAFTags.hasNext()) {
								tag = CAFTags.next();
								tagJsonArray.add(tag.getTagID());
							}
							logger.info("Setting Tags Property {}", tagJsonArray);
							node.setProperty(TAGS_PROP, new Gson().fromJson(tagJsonArray, String[].class));
							logger.info("Getting Tags Property {}", node.getProperties(TAGS_PROP).toString());
						}
					}
					session.refresh(true);
					session.save();
					tagJsonObject.add("tagJson", tagJsonArray);
					resp.setContentType(CAFConstants.APPLICATION_JSON);
					resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
					resp.setStatus(SlingHttpServletResponse.SC_OK);
				}
			}
		} catch (RepositoryException e) {
			logger.error("Exception occurred in doPost {} ", ExceptionUtils.getStackTrace(e));
			resp.setStatus(SlingHttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}

		resp.getWriter().write(tagJsonObject.toString());
		logger.debug("End of final block{}", tagJsonObject.toString());
	}
}
