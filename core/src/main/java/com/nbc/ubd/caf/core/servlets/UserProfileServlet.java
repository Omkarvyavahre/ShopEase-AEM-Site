package com.nbc.ubd.caf.core.servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.codec.binary.Base64;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to return user profile data for oauth",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/oap", methods = HttpConstants.METHOD_POST)
public class UserProfileServlet extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {

		logger.trace("Inside doPost() of {}", this.getClass().toString());
		String strToken = req.getParameter("oauth2_access_token");
		String r = req.getParameter("r");

		String[] chunks = strToken.split("\\.");
		byte[] payloadBytes = Base64.decodeBase64(chunks[1]);
		String decodedJsonString = new String(payloadBytes);

		JsonObject returnObject;

		JsonObject obj;

		if (r.equals("1")) {
			//String r1 = "{\"localizedLastName\":\"any\",\"id\":\"any\",\"localizedFirstName\":\"any\"}";
			obj = new Gson().fromJson(decodedJsonString, JsonObject.class);
			obj.add("id", obj.get("email"));
		} else {
			//String r2 = "{\"elements\":[{\"handle~\":{\"emailAddress\":\"any\"},\"handle\":\"urn:li:emailAddress:149409680\"}]}";
			obj = new Gson().fromJson("{}", JsonObject.class);
		}

		returnObject = obj;

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.setStatus(SlingHttpServletResponse.SC_OK);

		logger.debug("In finally block of doPost()");
		resp.getWriter().write(returnObject.toString());

		logger.trace("End of doPost() {}", this.getClass());
	}
}