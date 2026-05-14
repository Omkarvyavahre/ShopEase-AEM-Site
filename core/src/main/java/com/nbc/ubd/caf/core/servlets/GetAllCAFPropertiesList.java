package com.nbc.ubd.caf.core.servlets;

import com.adobe.granite.ui.components.ds.DataSource;
import com.adobe.granite.ui.components.ds.SimpleDataSource;
import com.adobe.granite.ui.components.ds.ValueMapResource;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceMetadata;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.api.wrappers.ValueMapDecorator;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Get a list of all the CAF properties (movies/shows/IP). Must be in the local administrators group.",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/caf-properties", methods = HttpConstants.METHOD_GET)
public class GetAllCAFPropertiesList extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) {
		List<Resource> fakeResourceList = new ArrayList<Resource>();

		try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

			TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
			Tag namespace = tagManager.resolve("/content/cq:tags/caf-tags/property");
			if (namespace == null) {
				logger.error("Unable to resolve [ {} ] to a Tag namespace", namespace);
			} else {
				logger.debug("Namespace not null -- Inside else");
				final Iterator<Tag> CAFTags = namespace.listChildren();
				while (CAFTags.hasNext()) {
					Tag tag = CAFTags.next();
					ValueMap vm = new ValueMapDecorator(new HashMap<String, Object>());
					vm.put("value", tag.getName());
					vm.put("text", tag.getTitle());
					fakeResourceList.add(new ValueMapResource(request.getResourceResolver(), new ResourceMetadata(), JcrConstants.NT_UNSTRUCTURED, vm));
				}
			}
		}

		//Create a DataSource that is used to populate the drop-down control
		DataSource ds = new SimpleDataSource(fakeResourceList.iterator());
		request.setAttribute(DataSource.class.getName(), ds);
	}
}
