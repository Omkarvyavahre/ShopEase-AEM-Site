package com.nbc.ubd.caf.core.models;

import com.adobe.granite.security.user.UserProperties;
import com.adobe.granite.security.user.UserPropertiesManager;
import com.adobe.granite.security.user.UserPropertiesService;
import com.google.gson.*;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.RSG.*;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;

import com.google.gson.reflect.TypeToken;
import org.apache.http.HttpEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.RepositoryException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Model(
		adaptables = {Resource.class, SlingHttpServletRequest.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL
)
public class RSGLicenseeContext {

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Self
	private SlingHttpServletRequest request;

	@Inject
	@Required
	private UserPropertiesService userPropertiesService;

	@Inject
	@Required
	private AzureFunctionsConfig azureFunctionsConfig;

	@Getter
	private Map<String, String> profileData = new HashMap<>();

	@Getter
	private List<RSGContract> contracts = new ArrayList<>();

	@Getter
	private List<RSGProperty> distinctProperties = new ArrayList<>();

	@Getter
	private List<RSGTerritory> distinctTerritories = new ArrayList<>();

	@Getter
	private List<RSGCategory> distinctProductTypes = new ArrayList<>();

	@Getter
	private String contractsMatrixJson;

	private ConcurrentHashMap<Integer, List<RSGCategory>> categoryParents = new ConcurrentHashMap<>();

	public String getCategoryParentsJson() {
		try {
			Gson gson = new GsonBuilder().disableHtmlEscaping().create();
			return gson.toJson(categoryParents);
		} catch (Exception e) {
			logger.error("Error serializing categoryParents to JSON: {}", e.getMessage(), e);
			return "{}";
		}
	}

	@Getter
	private List<RSGChannel> distinctChannels = new ArrayList<>();

	@Getter
	private List<String> companyGroupEmails = new ArrayList<>();

	@Getter
	private Map<String, List<String>> approvalStageMappings = new HashMap<>();

	@Getter
	private List<String> approvalStages = new ArrayList<>();

	// --- Country code derived from Generic List ---
	private static final String COUNTRY_LIST_PATH =
			"/etc/acs-commons/lists/caf-forms/dropwdown-values/countries/jcr:content/list";

	public String getCountryCode() {
		String countryDisplay = profileData.get("country");
		if (countryDisplay == null || countryDisplay.isEmpty()) {
			return null;
		}

		try {
			ResourceResolver resolver = request.getResourceResolver();
			Resource list = resolver.getResource(COUNTRY_LIST_PATH);
			if (list != null) {
				for (Resource item : list.getChildren()) {
					ValueMap vm = item.getValueMap();
					String title = vm.get("jcr:title", String.class);
					String value = vm.get("value", String.class);
					if (title != null && title.equalsIgnoreCase(countryDisplay)) {
						return value;
					}
				}
			}
		} catch (Exception e) {
			// swallow errors to not break rendering
		}
		return null;
	}

	@PostConstruct
	protected void init() {

		List<String> companyIds = new ArrayList<>();

		try {
			ResourceResolver resolver = request.getResourceResolver();
			UserPropertiesManager upm = userPropertiesService.createUserPropertiesManager(resolver);
			UserProperties props = upm.getUserProperties(request.getUserPrincipal().getName(), CAFConstants.PROFILE);

			if (props != null) {
				for (String key : new String[]{
						CAFConstants.PROFILE_FIRSTNAME,
						CAFConstants.PROFILE_LASTNAME,
						CAFConstants.PROFILE_EMAIL,
						CAFConstants.PROFILE_COMPANYNAME,
						CAFConstants.PROFILE_JOBTITLE,
						CAFConstants.PROFILE_STREET,
						CAFConstants.PROFILE_CITY,
						CAFConstants.PROFILE_PROVINCE,
						CAFConstants.PROFILE_POSTALCODE,
						CAFConstants.PROFILE_COUNTRY,
						CAFConstants.PROFILE_PHONENUMBER
				}) {
					String _key = key.replace(CAFConstants.PROFILE + CAFConstants.BACKSLASH, "");
					Object val = props.getProperty(_key);
					if (val != null) {
						profileData.put(_key, val.toString());
					}
				}
			}

			// --- Collect company group members (emails) ---
			UserManager userManager = resolver.adaptTo(UserManager.class);
			if (userManager != null) {
				Authorizable currentUser = userManager.getAuthorizable(request.getUserPrincipal().getName());
				if (currentUser instanceof User) {
					Iterator<Group> groups = ((User) currentUser).memberOf();
					Set<String> groupIds = new HashSet<>();
					while (groups.hasNext()) {
						Group group = groups.next();
						String groupId = group.getID();
						if (groupId.toLowerCase().startsWith("automated_company_")) {
							groupIds.add(groupId);
							companyIds.add(StringUtils.substringAfterLast(groupId, "_"));
						}
					}

					Set<String> emails = new TreeSet<>(String.CASE_INSENSITIVE_ORDER); // sorted
					for (String groupId : groupIds) {
						Authorizable groupAuth = userManager.getAuthorizable(groupId);
						if (groupAuth instanceof Group) {
							Iterator<Authorizable> members = ((Group) groupAuth).getMembers();
							while (members.hasNext()) {
								Authorizable member = members.next();
								if (member instanceof User) {
									String email = ((User) member).getProperty("profile/email") != null ?
											((User) member).getProperty("profile/email")[0].getString() : null;
									if (email != null && !email.equalsIgnoreCase(profileData.get("email"))) {
										emails.add(email);
									}
								}
							}
						}
					}
					companyGroupEmails.addAll(emails);
				}
			}

		} catch (RepositoryException e) {
			logger.error("error", e);
		}

		ResourceResolver resolver = request.getResourceResolver();
		Gson gson = new GsonBuilder()
				.disableHtmlEscaping()
				.registerTypeAdapter(LocalDate.class,
						(JsonDeserializer<LocalDate>) (json, type, ctx) -> LocalDate.parse(json.getAsString()))
				.registerTypeAdapter(LocalDate.class,
						(JsonSerializer<LocalDate>) (date, type, ctx) -> new JsonPrimitive(date.toString()))
				.create();

		// Iterate all companies the current user belongs to
		for (String companyId : companyIds) {
			String contractsPath = CAFUtils.UserAndGroupUtils.GetCompanyContractsFolderPath(Integer.parseInt(companyId))
					+ CAFConstants.BACKSLASH
					+ CAFConstants.CONTRACTS;

			Resource contractsRes = resolver.getResource(contractsPath);
			if (contractsRes == null) {
				logger.debug("No contract data found for company {}", companyId);
				continue;
			}

			ValueMap vm = contractsRes.getValueMap();
			String[] dataArray = vm.get("data", String[].class);

			if (dataArray == null || dataArray.length == 0) {
				continue;
			}

			List<RSGContract> _contracts = Arrays.stream(dataArray)
					.filter(StringUtils::isNotBlank)
					.map(json -> {
						try {
							return gson.fromJson(json, RSGContract.class);
						} catch (JsonSyntaxException e) {
							logger.warn("Skipping invalid contract JSON for company {}: {}", contractsRes.getPath(), e.getMessage());
							return null;
						}
					})
					.filter(Objects::nonNull)
					.filter(CAFUtils.UserAndGroupUtils::IsRSGContractValid)
					.collect(Collectors.toList());

			if (!_contracts.isEmpty()) {
				contracts.addAll(_contracts);
			}
		}

		distinctProperties = buildDistinctSortedList(
				contracts,
				RSGContract::getProperties,
				RSGProperty::getPropertyId,
				RSGProperty::getPropertyName,
				"Properties"
		);

		distinctTerritories = buildDistinctSortedList(
				contracts,
				RSGContract::getTerritories,
				RSGTerritory::getTerritoryId,
				RSGTerritory::getTerritoryName,
				"Territories"
		);

		distinctProductTypes = buildDistinctSortedList(
				contracts,
				RSGContract::getCategories,
				RSGCategory::getCategoryId,
				RSGCategory::getCategoryName,
				"Product Types"
		);

		for (RSGCategory cat : distinctProductTypes) {
			try {
				if (cat == null || StringUtils.isBlank(cat.getCategoryId())) {
					continue;
				}

				int categoryId = Integer.parseInt(cat.getCategoryId());
				// Only compute if not already cached
				categoryParents.computeIfAbsent(categoryId, id -> {
					try {
						List<RSGCategory> parents = CAFUtils.UserAndGroupUtils.GetParentCategories(
								String.format("%04d", id), // ensure consistent zero-padding
								resolver,
								logger
						);
						if (parents == null || parents.isEmpty()) {
							logger.debug("No parents found for category {}", id);
							return List.of();
						} else {
							logger.debug("Cached {} parent(s) for category {}", parents.size(), id);
							return parents;
						}
					} catch (Exception e) {
						logger.error("Error retrieving parents for category {}: {}", id, e.getMessage(), e);
						return List.of();
					}
				});

			} catch (NumberFormatException e) {
				logger.warn("Invalid categoryId format for {}", cat.getCategoryId());
			}
		}

		distinctChannels = buildDistinctSortedList(
				contracts,
				RSGContract::getSalesChannels,
				RSGChannel::getChannelId,
				RSGChannel::getChannelName,
				"Channels"
		);

		// --- Build contractsMatrixJson for client-side filtering ---
		try {
			List<Map<String, Object>> matrixList = new ArrayList<>();

			for (RSGContract c : contracts) {
				if (c == null || StringUtils.isBlank(c.getContractIndivNo())) continue;

				Map<String, Object> entry = new HashMap<>();
				entry.put("contractIndivNo", c.getContractIndivNo());

				// --- Properties ---
				List<RSGProperty> props = Optional.ofNullable(c.getProperties()).orElse(Collections.emptyList());
				entry.put("properties", props.stream()
						.filter(Objects::nonNull)
						.map(p -> Map.of(
								"id", StringUtils.defaultString(p.getPropertyId(), ""),
								"name", StringUtils.defaultString(p.getPropertyName(), "")
						))
						.collect(Collectors.toList()));

				// --- Product Type (single category) ---
				List<RSGCategory> cats = Optional.ofNullable(c.getCategories()).orElse(Collections.emptyList());
				if (!cats.isEmpty()) {
					RSGCategory cat = cats.get(0);
					entry.put("productType", Map.of(
							"id", StringUtils.defaultString(cat.getCategoryId(), ""),
							"name", StringUtils.defaultString(cat.getCategoryName(), "")
					));
				} else {
					entry.put("productType", Map.of("id", "", "name", ""));
				}

				// --- Territories ---
				List<RSGTerritory> terrs = Optional.ofNullable(c.getTerritories()).orElse(Collections.emptyList());
				entry.put("territories", terrs.stream()
						.filter(Objects::nonNull)
						.map(t -> Map.of(
								"id", StringUtils.defaultString(t.getTerritoryId(), ""),
								"name", StringUtils.defaultString(t.getTerritoryName(), "")
						))
						.collect(Collectors.toList()));

				// --- Sales Channels ---
				List<RSGChannel> chans = Optional.ofNullable(c.getSalesChannels()).orElse(Collections.emptyList());
				entry.put("salesChannels", chans.stream()
						.filter(Objects::nonNull)
						.map(ch -> Map.of(
								"id", StringUtils.defaultString(ch.getChannelId(), ""),
								"name", StringUtils.defaultString(ch.getChannelName(), "")
						))
						.collect(Collectors.toList()));

				// --- Optional metadata for Contract dropdown ---
				entry.put("termStartDt", c.getTermStartDt() != null ? c.getTermStartDt().toString() : "");
				entry.put("termEndDt", c.getTermEndDt() != null ? c.getTermEndDt().toString() : "");
				entry.put("dealMaker", c.getDealMaker());
				entry.put("status", c.getCurrentStatus());

				matrixList.add(entry);
			}

			Gson matrixGson = new GsonBuilder().disableHtmlEscaping().create();
			this.contractsMatrixJson = matrixGson.toJson(matrixList);
			logger.info("Built contractsMatrixJson with {} contract entries", matrixList.size());

		} catch (Exception e) {
			logger.error("Error building contractsMatrixJson: {}", e.getMessage(), e);
			this.contractsMatrixJson = "[]";
		}

		logger.info("Loaded {} contract(s) across {} company(ies) for user {}",
				contracts.size(), companyIds.size(), request.getUserPrincipal().getName());


		// --- Approval Stage Mappings (expand from spreadsheet) ---
		approvalStageMappings.put("Publishing: Magazines", Arrays.asList(
				"Outline",
				"Concept Development",
				"Internal Review",
				"Final Submission"
		));

		approvalStageMappings.put("Publishing: Books", Arrays.asList(
				"Outline",
				"Draft",
				"Final Proof",
				"Approval"
		));

		approvalStages.add("Outline");
		approvalStages.add("Sample submission only");
		approvalStages.add("Complete manuscript");
		approvalStages.add("Cover design");
		approvalStages.add("Final files");
	}

	private <T> List<T> buildDistinctSortedList(
			List<RSGContract> contracts,
			Function<RSGContract, List<T>> listExtractor,
			Function<T, String> idExtractor,
			Function<T, String> nameExtractor,
			String logLabel) {

		try {
			return contracts.stream()
					.filter(Objects::nonNull)
					.flatMap(contract -> {
						List<T> list = listExtractor.apply(contract);
						return list != null ? list.stream() : Stream.empty();
					})
					.filter(Objects::nonNull)
					.collect(Collectors.collectingAndThen(
							Collectors.toMap(
									idExtractor,
									Function.identity(),
									(a, b) -> a // keep first duplicate
							),
							map -> map.values().stream()
									.sorted(Comparator.comparing(
											t -> nameExtractor.apply(t).toLowerCase(Locale.ROOT)
									))
									.collect(Collectors.toList())
					));
		} catch (Exception e) {
			logger.error("Error building distinct {} list", logLabel, e);
			return Collections.emptyList();
		}
	}

	/**
	 * Fetch active contracts (with enriched properties) for one or more companies.
	 */
	public List<RSGContract> getActiveContracts(List<String> companyIds) throws IOException {
		if (companyIds == null || companyIds.isEmpty()) {
			logger.warn("No company IDs provided.");
			return List.of();
		}

		Gson gson = new Gson();

		// Build POST body
		Map<String, Object> payload = new HashMap<>();
		payload.put("companyIds", companyIds);
		String jsonBody = gson.toJson(payload);

		// Build request URL (append function key if present)
		final String azureUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_rsg_active_contracts_uri();
		final String azureCode = azureFunctionsConfig.getAzure_key();
		final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

		HttpPost httpPost = new HttpPost(azureUrl);
		httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
		httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
		httpPost.setHeader(azureKeyHeader, azureCode);

		logger.info("Calling Azure Function: {} for {} company IDs", azureUrl, companyIds.size());

		httpPost.setEntity(new StringEntity(jsonBody, ContentType.APPLICATION_JSON));

		try (CloseableHttpClient httpClient = HttpClients.createDefault();
			 CloseableHttpResponse response = httpClient.execute(httpPost)) {

			int status = response.getStatusLine().getStatusCode();
			HttpEntity entity = response.getEntity();
			String responseBody = entity != null
					? EntityUtils.toString(entity, StandardCharsets.UTF_8)
					: "";

			if (status >= 200 && status < 300) {
				logger.info("Azure Function returned {} ({} bytes)", status, responseBody.length());

				// Parse JSON (matches Function’s response { results: [...] })
				Type resultType = new TypeToken<Map<String, Object>>() {
				}.getType();
				Map<String, Object> envelope = gson.fromJson(responseBody, resultType);

				String resultsJson = gson.toJson(envelope.get("results"));
				Type listType = new TypeToken<List<RSGContract>>() {
				}.getType();
				return gson.fromJson(resultsJson, listType);
			} else {
				logger.error("Azure Function returned {}: {}", status, responseBody);
				throw new IOException("Failed to retrieve contracts. HTTP " + status);
			}
		}
	}

	// Overload for single companyId
	public List<RSGContract> getActiveContracts(String companyId) throws IOException {
		return getActiveContracts(Arrays.asList(companyId));
	}
}
