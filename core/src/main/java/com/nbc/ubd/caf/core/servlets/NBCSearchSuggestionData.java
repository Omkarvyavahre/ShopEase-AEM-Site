package com.nbc.ubd.caf.core.servlets;

import com.google.gson.JsonArray;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.query.*;
import javax.servlet.Servlet;
import javax.servlet.ServletException;
import java.io.IOException;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to return search suggestions",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/suggestions", methods = HttpConstants.METHOD_GET, extensions = "json")
public class NBCSearchSuggestionData extends SlingSafeMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	protected void doGet(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws ServletException, IOException {

		logger.trace("Inside doGet() of NBCSearchSuggestionData");

		final Session session = req.getResourceResolver().adaptTo(Session.class);

		final JsonArray suggestions = new JsonArray();

		String reqParam = "";
		if (null != req.getParameter("search")) {
			reqParam = req.getParameter("search");
		}

		logger.debug("Search ReqParam {}", reqParam);

		if (!StringUtils.isEmpty(reqParam)) {

			String queryString = "SELECT [rep:suggest()]  FROM [dam:Asset] WHERE SUGGEST('" + reqParam.replaceAll("'", "''") + "') ";

			logger.debug("QueryString {}", queryString);

			try {
				if (null != session) {
					QueryManager queryManager = session.getWorkspace().getQueryManager();
					Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
					QueryResult result = query.execute();
					RowIterator rows = result.getRows();

					while (rows.hasNext()) {
						suggestions.add(((Row) rows.next()).getValue("rep:suggest()").getString());
					}
				}
			} catch (RepositoryException e) {
				logger.error("Exception occurred ReqParam {}", ExceptionUtils.getStackTrace(e));
			}
		}

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.getWriter().write(suggestions.toString());

		logger.debug("End of NBCSearchSuggestionData servlet {}", suggestions);
	}

}