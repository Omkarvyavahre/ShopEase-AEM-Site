package com.nbc.ubd.caf.core.servlets;

import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.search.PredicateGroup;
import com.day.cq.search.QueryBuilder;
import com.day.cq.search.result.Hit;
import com.day.cq.search.result.SearchResult;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import javax.jcr.query.*;
import javax.servlet.Servlet;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

@Component(immediate = true, service = Servlet.class, property = {
		Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to test queries.",
		"service.ranking=" + 1001 })
@SlingServletResourceTypes(resourceTypes = "caf/components/services/test-queries", methods = HttpConstants.METHOD_POST)
public class TestQueriesServlet extends SlingAllMethodsServlet {

	private static final long serialVersionUID = 1L;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Reference
	private transient QueryBuilder queryBuilder;

	@Override
	protected void doPost(final SlingHttpServletRequest req, final SlingHttpServletResponse resp)
			throws IOException {

		logger.trace("Inside doGet() of {}", this.getClass());

		ResourceResolver resourceResolver = req.getResourceResolver();
		Session session = resourceResolver.adaptTo(Session.class);

		JsonObject returnObject = new JsonObject();

		if (null != session) {

			long resultsSize = 0;
			long runTime = 0;

			try {
				Pair<JsonObject, SlingHttpServletResponse> reqInput = CAFUtils.GetJsonFromRequestInput(req, resp);
				JsonObject obj = reqInput.getLeft();
				if (reqInput.getRight().getStatus() == SlingHttpServletResponse.SC_BAD_REQUEST) {
					return;
				}

				JsonObject jsonObject = new Gson().fromJson(obj, JsonObject.class);

				if (null != jsonObject && jsonObject.has("query")) {

					String queryType = jsonObject.get("queryType").getAsString();
					String queryString = jsonObject.get("query").getAsString();

					boolean pathsOnly = false;
					String strPathsOnly = "pathsOnly";
					if (jsonObject.has(strPathsOnly)) {
						pathsOnly = jsonObject.get(strPathsOnly).getAsBoolean();
					}

					boolean omitIfSelectivePropertyNotFound = false;
					String strOmitIfSelectivePropertyNotFound = "omitIfSelectivePropertyNotFound";
					if (jsonObject.has(strOmitIfSelectivePropertyNotFound)) {
						omitIfSelectivePropertyNotFound = jsonObject.get(strOmitIfSelectivePropertyNotFound).getAsBoolean();
					}

					try {
						queryString = URLDecoder.decode(queryString, StandardCharsets.UTF_8.name());
					} catch (UnsupportedEncodingException e) {
						logger.error("UTF8 decoding error", e);
					}

					if (!StringUtils.isEmpty(queryType)) {

						SimpleDateFormat sdf = new SimpleDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT);
						Gson gson = new Gson();

						if (queryType.equalsIgnoreCase("sql2")) {

							QueryManager queryManager = session.getWorkspace().getQueryManager();
							Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);

							long startTime = System.currentTimeMillis();
							QueryResult results = query.execute();
							runTime = System.currentTimeMillis() - startTime;
							logger.debug("CAF TEST QUERY: query = {}", queryString);
							logger.debug("CAF TEST QUERY: duration = {} ms", runTime);

							resultsSize = results.getRows().getSize();
							logger.debug("CAF TEST QUERY: rows returned = {}", resultsSize);

							if (resultsSize > 0) {
								JsonArray hits = new JsonArray();
								RowIterator it = results.getRows();
								while (it.hasNext()) {
									Row row = (Row) it.next();
									hits.add(gson.toJson(row));
								}

								if (hits.size() > 0) {
									returnObject.add("hits", hits);
								}
							}

						} else if (queryType.equalsIgnoreCase("querybuilder")) {

							PredicateGroup root = null;
							Map<String, String> params = new HashMap<>();

							logger.debug("**** Complete Search Query ***** {}", queryString);

							String[] keyvals = queryString.split("&");
							for (String strKeyval : keyvals) {
								String[] keyval = strKeyval.split("=");
								params.put(keyval[0], keyval[1]);
							}

							root = PredicateGroup.create(params);
							com.day.cq.search.Query query = this.queryBuilder.createQuery(root, session);

							long startTime = System.currentTimeMillis();
							SearchResult results = query.getResult();
							runTime = System.currentTimeMillis() - startTime;
							logger.debug("CAF TEST QUERY: query = {}", queryString);
							logger.debug("CAF TEST QUERY: duration = {} ms", runTime);

							resultsSize = results.getTotalMatches();
							logger.debug("CAF TEST QUERY: rows returned = {}", resultsSize);

							if (resultsSize > 0) {
								JsonArray hits = new JsonArray();

								for (Hit hit : results.getHits()) {

									boolean skip = false;

									JsonObject jHit = new JsonObject();
									ValueMap properties = hit.getProperties();
									jHit.addProperty("path", hit.getPath());

									Node node = session.getNode(hit.getPath());

									if (!pathsOnly || omitIfSelectivePropertyNotFound) {
										// selective?
										if (params.containsKey("p.hits") && params.get("p.hits").equals("selective") && params.containsKey("p.properties")) {
											String[] arrHitProperties = params.get("p.properties").split(" ");
											for (String propertyName : arrHitProperties) {
												if (!propertyName.equals(JcrConstants.JCR_PATH)) {
													Property property = null;
													if (node.hasProperty(propertyName)) {
														property = node.getProperty(propertyName);
													} else if (omitIfSelectivePropertyNotFound) {
														skip = true;
														break;
													}

													if (!pathsOnly && null != property) {
														if (property.getType() == PropertyType.DATE) {
															Calendar cal = property.getDate();
															jHit.addProperty(propertyName, sdf.format(cal.getTime()));
														} else {
															jHit.addProperty(propertyName, CAFUtils.getPropertyValueAsString(property, false));
														}
													}
												}
											}
										}

										// not selective
										else {
											for (Map.Entry<String, Object> entry : properties.entrySet()) {
												String propertyName = entry.getKey();

												Property property = null;
												if (node.hasProperty(propertyName)) {
													property = node.getProperty(propertyName);
												}

												if (null != property) {
													if (property.getType() == PropertyType.DATE) {
														Calendar cal = property.getDate();
														jHit.addProperty(propertyName, sdf.format(cal.getTime()));
													} else {
														jHit.addProperty(propertyName, CAFUtils.getPropertyValueAsString(property, false));
													}
												}
											}
										}
									}

									if (!skip) {
										hits.add(jHit);
									}
								}

								if (!hits.isEmpty()) {
									returnObject.add("hits", hits);
								}
							}
						}
					}

					returnObject.addProperty("runtime_ms", runTime);
					returnObject.addProperty("numrows", resultsSize);
					returnObject.addProperty("query", queryString);
				}
			} catch (RepositoryException e) {
				String err = "error running query";
				logger.error(err, e);
				returnObject.addProperty("error", e.getMessage());
			}
		}

		resp.setContentType(CAFConstants.APPLICATION_JSON);
		resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
		resp.getWriter().write(returnObject.toString());

	}
}