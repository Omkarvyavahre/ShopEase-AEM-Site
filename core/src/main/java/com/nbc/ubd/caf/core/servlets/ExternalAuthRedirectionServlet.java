package com.nbc.ubd.caf.core.servlets;

import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import java.io.IOException;
import java.net.URLDecoder;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF / ULH servlet to redirect users once logged in",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/authredirect", methods = HttpConstants.METHOD_GET)
public class ExternalAuthRedirectionServlet extends SlingSafeMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doGet(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		// this method simply redirects after user has accessed and authenticated against the given resource type node
		logger.trace("Inside doGet() of {}", this.getClass().toString());

		String redirectUri = "/";

		String loc = req.getParameter("loc");
		if (StringUtils.isNotEmpty(loc)) {
			redirectUri = URLDecoder.decode(loc, "UTF-8");
		}

		resp.sendRedirect(redirectUri);
	}
}