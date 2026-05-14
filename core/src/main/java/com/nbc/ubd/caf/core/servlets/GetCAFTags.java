package com.nbc.ubd.caf.core.servlets;

import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.Collectors;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to get CAF tag id and label pairs",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/get-caf-tags", methods = HttpConstants.METHOD_GET)
public class GetCAFTags extends SlingSafeMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	private static final String TAG_PATH = CAFConstants.CAF_TAGS_ROOT;

	@Override
	protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) throws IOException {
		ResourceResolver resourceResolver = request.getResourceResolver();
		TagManager tagManager = resourceResolver.adaptTo(TagManager.class);

		if (tagManager == null) {
			response.setStatus(SlingHttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			response.getWriter().write("Tag Manager is not available.");
			return;
		}

		Tag rootTag = tagManager.resolve(TAG_PATH);
		if (rootTag == null) {
			response.setStatus(SlingHttpServletResponse.SC_NOT_FOUND);
			response.getWriter().write("Tag path not found.");
			return;
		}

		Map<String, String> tagsMap = new HashMap<>();
		fetchNestedTags(rootTag, tagsMap);

		response.setContentType("application/json");
		response.getWriter().write(
				tagsMap.entrySet()
						.stream()
						.map(entry -> {
							String key = entry.getKey();
							String value = sanitizeJson(entry.getValue());
							return String.format("\"%s\":\"%s\"", key, value);
						})
						.collect(Collectors.joining(",", "{", "}"))
		);
	}

	private void fetchNestedTags(Tag tag, Map<String, String> tagsMap) {
		tagsMap.put(tag.getTagID(), tag.getTitle());
        for (Iterator<Tag> it = tag.listAllSubTags(); it.hasNext(); ) {
            Tag childTag = it.next();
            tagsMap.put(childTag.getTagID(), childTag.getTitle());
        }
	}

	private String sanitizeJson(String input) {
		if (input == null) {
			return "";
		}
		return input.replaceAll("[\\u0000-\\u001F\\u007F-\\u009F]", "") // Remove control characters
				.replace("\\", "\\\\") // Escape backslashes
				.replace("\"", "\\\"") // Escape double quotes
				.replace("\n", "\\n")     // Escape newlines
				.replace("\r", "\\r")     // Escape carriage returns
				.replace("\t", "\\t");    // Escape tabs
	}
}
