package com.nbc.ubd.caf.core.utilities;

import com.adobe.acs.commons.util.CookieUtil;
import com.adobe.granite.asset.api.Asset;
import com.adobe.granite.asset.api.Rendition;
import com.adobe.granite.crypto.CryptoException;
import com.adobe.granite.crypto.CryptoSupport;
import com.day.cq.commons.Externalizer;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.commons.jcr.JcrUtil;
import com.day.cq.dam.api.DamConstants;
import com.day.cq.replication.*;
import com.day.cq.search.Predicate;
import com.day.cq.search.PredicateGroup;
import com.day.cq.search.eval.TypePredicateEvaluator;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.day.cq.wcm.api.NameConstants;
import com.day.cq.wcm.api.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.EmailSettingsConfig;
import com.nbc.ubd.caf.core.config.EncryptionConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionModel;
import com.nbc.ubd.caf.core.pojos.AzureUserCollections.AzureUserCollectionsModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import com.nbc.ubd.caf.core.pojos.RSG.RSGCategory;
import com.nbc.ubd.caf.core.pojos.RSG.RSGCompany;
import com.nbc.ubd.caf.core.pojos.RSG.RSGContract;
import com.nbc.ubd.caf.core.pojos.SearchResultsMetadataRequest.SearchResultsExtendedMetadataItem;
import com.nbc.ubd.caf.core.pojos.ValidatedCollection;
import com.nbc.ubd.caf.core.pojos.WatermarkInfo;
import com.nbc.ubd.caf.core.services.UserCollectionService;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.commons.mail.EmailException;
import org.apache.commons.mail.HtmlEmail;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpStatus;
import org.apache.http.NameValuePair;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.entity.mime.content.InputStreamBody;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.jackrabbit.api.security.authorization.PrincipalSetPolicy;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.commons.JcrUtils;
import org.apache.jackrabbit.oak.spi.security.principal.PrincipalImpl;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.resource.*;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.jcr.base.util.AccessControlUtil;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.joda.time.DateTime;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.*;
import javax.jcr.query.*;
import javax.jcr.security.AccessControlManager;
import javax.jcr.security.AccessControlPolicy;
import javax.jcr.security.AccessControlPolicyIterator;
import javax.mail.internet.AddressException;
import javax.mail.internet.InternetAddress;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class CAFUtils {

    private static final Logger logger = LoggerFactory.getLogger(CAFUtils.class);

    /**
     * This method returns ResourceResolver for the given system user configured as
     * service user. Use best practice of using with try with resource or close in a finally block
     *
     * @param subServiceName system username configured for service.
     * @return ResourceResolver for the given system user. Returns null in case of
     * an exception.
     */
    public static ResourceResolver getServiceResourceResolver(final String subServiceName) {
        final BundleContext bundleContext = FrameworkUtil.getBundle(CAFUtils.class).getBundleContext();
        final ServiceReference<?> factoryReference = bundleContext
                .getServiceReference(ResourceResolverFactory.class.getName());
        final ResourceResolverFactory resolverFactory = (ResourceResolverFactory) bundleContext
                .getService(factoryReference);

        return getServiceResourceResolver(subServiceName, resolverFactory);
    }

    /**
     * This method returns ResourceResolver for the given system user configured as
     * service user. Use best practice of using with try with resource or close in a finally block
     *
     * @param subServiceName  system username configured for service.
     * @param resolverFactory
     * @return ResourceResolver for the given system user. Returns null in case of
     * an exception.
     */
    public static ResourceResolver getServiceResourceResolver(final String subServiceName,
                                                              final ResourceResolverFactory resolverFactory) {
        final Map<String, Object> authInfo = Collections.singletonMap(ResourceResolverFactory.SUBSERVICE,
                subServiceName);
        try {
            return resolverFactory.getServiceResourceResolver(authInfo);
        } catch (final LoginException e) {
            logger.error("Unable to login for service user {} {}", e.getMessage(), e);
        }
        return null;
    }

    public static String getPdfRenditionPath(Resource resource, Logger log) {
        String pdfRenditionURL = null;
        if (null == resource) {
            logger.warn("null resource provided");
        } else {
            String pdfMimetype = "application/pdf";

            Asset asset = resource.adaptTo(Asset.class);
            for (Iterator<? extends Rendition> renditions = asset.listRenditions(); renditions.hasNext(); ) {
                Rendition rendition = renditions.next();
                if (rendition.getMimeType().equals(pdfMimetype)) {
                    pdfRenditionURL = rendition.getPath();
                    break;
                }
            }
        }

        return pdfRenditionURL;
    }

    public static HashSet<String> sortHashSet(HashSet<String> values) {

        List<String> sortedAllowedPaths = new ArrayList<>(values);
        Collections.sort(sortedAllowedPaths);
        return new HashSet<>(sortedAllowedPaths);
    }

    public static Node addLastModifiedBy(Session serviceSession, Node node) throws RepositoryException {
        // add last modified by as a profile property
        ValueFactory valueFactory = serviceSession.getValueFactory();
        Value lastModifiedBy = valueFactory.createValue(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER, PropertyType.STRING);
        node.setProperty(NameConstants.PN_PAGE_LAST_MOD_BY, lastModifiedBy);
        node.setProperty(JcrConstants.JCR_LAST_MODIFIED_BY, lastModifiedBy);

        return node;
    }

    public static boolean isValidEmailAddress(String email) {
        boolean result = true;
        try {
            InternetAddress emailAddr = new InternetAddress(email);
            emailAddr.validate();
        } catch (AddressException ex) {
            result = false;
        }
        return result;
    }

    public static HtmlEmail addAdminAddressesFromConfig(HtmlEmail email, EmailSettingsConfig config, String site) throws EmailException {
        String adminAddressesFromConfig = "";
        if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_CAF)) {
            adminAddressesFromConfig = config.getAdmin_email_addresses_as_csv();
        } else if (site.equalsIgnoreCase(CAFConstants.USER_SITE_VALUE_ULH)) {
            adminAddressesFromConfig = config.getAdmin_email_addresses_as_csv_ulh();
        }

        if (!StringUtils.isEmpty(adminAddressesFromConfig)) {
            String[] arrAdminAddressesFromConfig = adminAddressesFromConfig.split(",");
            for (String adminEmailAddressFromConfig : arrAdminAddressesFromConfig) {
                if (!StringUtils.isEmpty(adminEmailAddressFromConfig)) {
                    if (isValidEmailAddress(adminEmailAddressFromConfig)) {
                        email.addTo(adminEmailAddressFromConfig);
                    }
                }
            }
        }
        return email;
    }

    public static String getThemeMode(UserPreferencesService userPreferencesService, ResourceResolver resourceResolver, HttpServletRequest request, HttpServletResponse response) {
        // default to dark mode
        String theme_selection = "dark";

        AzureUserPreferencesModel userPreferencesModel = userPreferencesService.getUserPreferences(null, resourceResolver.adaptTo(Session.class), request, response);
        if (null != userPreferencesModel) {
            Collection<AzureUserPreferenceModel> preferences = userPreferencesModel.getUserPreferences();
            String _theme_selection = userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.THEME_SELECTION.name(), preferences);

            if (!StringUtils.isEmpty(_theme_selection)) {
                theme_selection = _theme_selection.toLowerCase();
            }
        }

        return theme_selection;
    }

    public static StringBuilder getEmailHeader() {
        StringBuilder htmlMsg = new StringBuilder();

        htmlMsg.append("<!DOCTYPE html><html><head><style>");
        htmlMsg.append(".logo-banner { width: 100%; border: none; } ");
        htmlMsg.append(".logo-banner td { background-color: #4a18ac; height: 25px; padding: 15px 10px; border: none; } ");
        htmlMsg.append(".logo-banner img { height: 25px; padding-top: 5px; } ");
        htmlMsg.append("div, p { padding-left: 5px; } ");
        htmlMsg.append("body { font-family: Arial; text-align: left; } ");
        htmlMsg.append(".text { padding: 30px 0px; font-family: Arial; text-align: left; } ");
        htmlMsg.append("table { font-family: Arial; border:1px solid #b3adad; border-collapse:collapse;padding:5px; } ");
        htmlMsg.append("table th { border:1px solid #b3adad; padding:5px; background: #400093; color: #ffffff; } ");
        htmlMsg.append("table td { border:1px solid #b3adad; padding:5px; background: #ffffff; color: #313030; } ");
        htmlMsg.append("</style></head>");

        // body tag
        htmlMsg.append("<body>");

        // logo
        htmlMsg.append("<table class='logo-banner'><tr>");
        htmlMsg.append("<td><a href=\"https://creativeassets.nbcuni.com\"><img src=\"https://www.nbcuniversal.com/_flysystem/s3-flysystem/nav_logo_0.png\" /></a></td>");
        htmlMsg.append("</tr></table>");

        return htmlMsg;
    }

    public static StringBuilder getEmailHeader_ULH() {
        StringBuilder htmlMsg = new StringBuilder();

        htmlMsg.append("<!DOCTYPE html><html><head><style>");
        htmlMsg.append(".logo-banner { width: 100%; border: none; } ");
        htmlMsg.append(".logo-banner td { background-color: #4a18ac; height: 25px; padding: 15px 10px; border: none; } ");
        htmlMsg.append(".logo-banner img { height: 25px; padding-top: 5px; } ");
        htmlMsg.append("div, p { padding-left: 5px; } ");
        htmlMsg.append("body { font-family: Arial; text-align: left; } ");
        htmlMsg.append(".text { padding: 30px 0px; font-family: Arial; text-align: left; } ");
        htmlMsg.append("table { font-family: Arial; border:1px solid #b3adad; border-collapse:collapse;padding:5px; } ");
        htmlMsg.append("table th { border:1px solid #b3adad; padding:5px; background: #400093; color: #ffffff; } ");
        htmlMsg.append("table td { border:1px solid #b3adad; padding:5px; background: #ffffff; color: #313030; } ");
        htmlMsg.append("</style></head>");

        // body tag
        htmlMsg.append("<body>");

        // logo
        htmlMsg.append("<table class='logo-banner'><tr>");
        htmlMsg.append("<td><a href=\"https://creativeassets.nbcuni.com\"><img src=\"https://www.nbcuniversal.com/_flysystem/s3-flysystem/nav_logo_0.png\" /></a></td>");
        htmlMsg.append("</tr></table>");

        return htmlMsg;
    }

    public static String cleanString(String str) {
        return str.replaceAll("[^\\w\\s]", "").replaceAll("[^\\w]", "-");
    }

    public static boolean replicateResourceAndTree(ResourceResolver resourceResolver, Resource res, Replicator replicator) {

        boolean success = true;

        String resPath = res.getPath();
        logger.debug("Activating " + resPath);

        try {
            Session session = resourceResolver.adaptTo(Session.class);

            ReplicationOptions replicationOptions = new ReplicationOptions();
            replicationOptions.setSynchronous(true);

            replicator.replicate(session, ReplicationActionType.ACTIVATE, resPath, replicationOptions);
        } catch (ReplicationException e) {
            logger.error("cannot replicate path " + resPath, e);
            success = false;
        }

        if (!res.getResourceType().equalsIgnoreCase("rep:Group")) {
            Iterator<Resource> childIt = resourceResolver.listChildren(res);
            while (childIt.hasNext()) {
                Resource childResource = childIt.next();
                replicateResourceAndTree(resourceResolver, childResource, replicator);
            }
        }

        return success;
    }

    public static String getNumericIntermediatePath(String initialPath, int code) {
        return initialPath + CAFConstants.BACKSLASH + (code / 1000);
    }

    public static String getRandomIntermediatePath(String initialPath) {
        return initialPath + CAFConstants.BACKSLASH + RandomStringUtils.randomAlphanumeric(1);
    }

    public static String[] groupsAlwaysOmittedFromRecursion() {
        return new String[]{
                "everyone"
        };
    }

    public static CAFConstants.FEATURE_FLAG getFeatureVersion(SlingHttpServletRequest request, String stringFlagFromConfig) {

        CAFConstants.FEATURE_FLAG featureFlag = null;

        try {
            if (null != request) {
                RequestParameter qstringParam = request.getRequestParameter(CAFConstants.QSTRING_FEATURE_FLAG);
                if (null != qstringParam) {
                    String strVersion = qstringParam.getString();
                    if (!StringUtils.isEmpty(strVersion)) {
                        featureFlag = getFeatureFlagFromString(strVersion);
                    }
                }
            }
        } finally {
            if (null == featureFlag) {
                featureFlag = getFeatureFlagFromString(stringFlagFromConfig);
            }
        }

        return featureFlag;
    }

    private static CAFConstants.FEATURE_FLAG getFeatureFlagFromString(String strVersion) {
        CAFConstants.FEATURE_FLAG featureFlag = CAFConstants.FEATURE_FLAG.VERSION1;

        if (!strVersion.equals(CAFConstants.FEATURE_FLAG.VERSION1.name())) {
            if (strVersion.equals(CAFConstants.FEATURE_FLAG.VERSION2.name())) {
                featureFlag = CAFConstants.FEATURE_FLAG.VERSION2;
            } else if (strVersion.equals(CAFConstants.FEATURE_FLAG.VERSION3.name())) {
                featureFlag = CAFConstants.FEATURE_FLAG.VERSION3;
            } else if (strVersion.equals(CAFConstants.FEATURE_FLAG.VERSION4.name())) {
                featureFlag = CAFConstants.FEATURE_FLAG.VERSION4;
            }
        }

        return featureFlag;
    }

    /**
     * @param setToTest
     * @return
     */
    public static HashSet<String> rollupPathsToNewSet(HashSet<String> setToTest) {

        if (null == setToTest || setToTest.size() <= 1) {
            return setToTest;
        }

        HashSet<String> consolidatedPathsSet = new HashSet<>();

        List<String> listToTest = new ArrayList<>(setToTest);
        Collections.sort(listToTest);

        String priorPath = "";
        for (String testPath : listToTest) {
            if (StringUtils.isEmpty(priorPath)) {
                consolidatedPathsSet.add(testPath); // doing this to have the first path added
                priorPath = testPath;
            } else {
                if (!testPath.startsWith(priorPath)) {
                    consolidatedPathsSet.add(testPath);
                    priorPath = testPath;
                }
            }
        }

        return consolidatedPathsSet;
    }

    public static String getPropertyValueAsString(Property property) throws RepositoryException {
        return getPropertyValueAsString(property, true);
    }

    public static String getPropertyValueAsString(Property property, boolean useDelimeterInsteadOfComma) throws RepositoryException {

        String returnValue = "";

        if (null == property) {
            return "";
        } else if (property.isMultiple()) {
            if (null == property.getValues()) {
                return "";
            } else {
                String concatenatedValues = "";
                for (Value value : property.getValues()) {
                    if (!StringUtils.isEmpty(concatenatedValues)) {
                        concatenatedValues += (useDelimeterInsteadOfComma ? CAFConstants.STRING_DELIMITER_LEVEL_1 : CAFConstants.COMMA);
                    }
                    concatenatedValues += value.getString();
                }
                returnValue = concatenatedValues;
            }
        } else {
            returnValue = property.getString();
        }

        return returnValue;
    }

    public static long getPropertyValueAsLong(String propertyName, Node node) {

        long returnValue = -1;

        try {
            if (null != node && node.hasProperty(propertyName)) {
                Property property = node.getProperty(propertyName);
                returnValue = property.getValue().getLong();
            }
        } catch (RepositoryException e) {
            logger.error("error getting long from " + propertyName, e);
        }

        return returnValue;
    }

    public static boolean isLastModifiedByNoTriggerAccount(Resource resource) {

        if (null != resource) {
            ValueMap properties = resource.adaptTo(ModifiableValueMap.class);
            if (null != properties) {

                // ignore if last modifier was the no trigger service account
                String key;
                if (properties.containsKey(NameConstants.PN_PAGE_LAST_MOD_BY)) {
                    key = NameConstants.PN_PAGE_LAST_MOD_BY;
                } else {
                    key = JcrConstants.JCR_LAST_MODIFIED_BY;
                }
                if (properties.containsKey(key)) {
                    String lastModifiedBy = properties.get(key, String.class);
                    if (!StringUtils.isEmpty(lastModifiedBy) && lastModifiedBy.equalsIgnoreCase(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {
                        logger.info("last modified by {}. exiting", CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER);
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public static boolean valueArrayAndStringArrayHaveSameItems(Value[] array1, String[] array2, boolean array1AllowedToHaveMore) throws RepositoryException {
        if (null == array1 && null == array2) {
            return true;

        } else if (null == array1) {
            return false;

        } else if (!array1AllowedToHaveMore) {
            if (null == array2) {
                return false;

            } else if (array1.length != array2.length) {
                return false;
            }

        } else {
            if (null == array2) {
                return true;

            } else if (array1.length < array2.length) {
                return false;
            }
        }

        List<String> listValues1 = new ArrayList<>();
        for (Value value : array1) {
            listValues1.add(value.getString());
        }

        for (String value : array2) {
            if (!listValues1.contains(value)) {
                return false;
            }
        }

        return true;
    }

    public static boolean valueArraysHaveSameItems(Value[] array1, Value[] array2, boolean array1AllowedToHaveMore) throws RepositoryException {
        if (null == array1 && null == array2) {
            return true;

        } else if (null == array1) {
            return false;

        } else if (!array1AllowedToHaveMore) {
            if (null == array2) {
                return false;

            } else if (array1.length != array2.length) {
                return false;
            }

        } else {
            if (null == array2) {
                return true;

            } else if (array1.length < array2.length) {
                return false;
            }
        }

        List<String> listValues1 = new ArrayList<>();
        for (Value value : array1) {
            listValues1.add(value.getString());
        }

        for (Value value : array2) {
            if (!listValues1.contains(value.getString())) {
                return false;
            }
        }

        return true;
    }

    public static boolean checkArrayEquality(String[] s1, Value[] v1) throws RepositoryException {
        if (null == s1 && null == v1) {
            return true;
        }

        if (null == s1 || null == v1) {
            return false;
        }

        int n = s1.length;
        if (n != v1.length) {
            return false;
        }

        for (int i = 0; i < n; i++) {
            if (!s1[i].equals(v1[i].getString())) {
                return false;
            }
        }

        return true;
    }

    public static String[] listToStringArray(List<String> list) {

        if (null == list) {
            return null;
        }

        // set value on user profile node
        String valueArr[] = new String[list.size()];
        int j = 0;
        for (String val : list) {
            valueArr[j++] = val;
        }

        return valueArr;
    }

    public static String[] hashSetToStringArray(HashSet<String> hashSet) {

        if (null == hashSet) {
            return null;
        }

        // set value on user profile node
        String valueArr[] = new String[hashSet.size()];
        int j = 0;
        for (String val : hashSet) {
            valueArr[j++] = val;
        }

        return valueArr;
    }

    public static Node setPropertyOnStringArrayProperty(Node node, String propertyName, String[] value) throws RepositoryException {

        // delete property if it's not multiple
        if (node.hasProperty(propertyName)) {
            if (!node.getProperty(propertyName).isMultiple()) {
                node.setProperty(propertyName, (Value) null);
            }
        }

        // set property
        node.setProperty(propertyName, value);

        return node;
    }

    public static boolean isCAFUser(String userNodePath, String userId) {
        // sso users are all under /home/users/nbcu-sso. Non-sso external CAF users will have their account as an email address with @
        if (!userNodePath.toLowerCase().contains("nbcu") && !userId.contains("@")) {
            logger.debug("not adding CAF default group for user not in an nbcu intermediate path, and not with @ in the username: {}", userId);
            return false;
        }
        return true;
    }

    public static String GetPathWithQuerystring(HttpServletRequest request) {
        String pathWithQuerystring = request.getRequestURI();

        if (!StringUtils.isEmpty(request.getQueryString())) {
            pathWithQuerystring += "?" + request.getQueryString();
        }

        return pathWithQuerystring;
    }

    public static String TrimEnd(String url) {
        if (url == null) return "";
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public static Pair<JsonObject, SlingHttpServletResponse> GetJsonFromRequestInput(SlingHttpServletRequest req, SlingHttpServletResponse resp) throws IOException {
        JsonObject obj = null;

        try {
            JsonReader reader = new JsonReader(new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8));
            reader.setLenient(true);
            obj = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (JsonParseException e) {
            logger.error("Failed to parse JSON from request", e);
            resp.setStatus(SlingHttpServletResponse.SC_BAD_REQUEST);
        }

        return Pair.of(obj, resp);
    }

    public static boolean addAuditEntriesFromPublishToAuthorForDownload(
            String userId, String[] assetPaths, String eventName, String u, String p,
            Externalizer externalizer, ResourceResolver serviceResourceResolver) {
        AtomicBoolean success = new AtomicBoolean(false);

        try (CloseableHttpClient httpClient = HttpClients.createSystem()) {
            // Basic auth header
            String authString = u + ":" + p;
            String encodedString = Base64.getEncoder().encodeToString(authString.getBytes());

            String servletUrlOnAuthor = externalizer.authorLink(serviceResourceResolver, "/")
                    + CAFConstants.AUDIT_MULTI_SERVLET_URL_SUFFIX;

            HttpPost httpPost = new HttpPost(servletUrlOnAuthor);
            httpPost.setHeader(HttpHeaders.AUTHORIZATION, "Basic " + encodedString);
            httpPost.setHeader(HttpHeaders.CONTENT_TYPE, "application/json");

            // Create JSON payload
            JsonObject jsonPayload = new JsonObject();
            jsonPayload.addProperty(CAFConstants.USER_ID, userId);
            JsonArray assetsArray = new JsonArray();
            for (String path : assetPaths) {
                assetsArray.add(path);
            }
            jsonPayload.add(CAFConstants.MULTI_ASSET_PATHS, assetsArray);
            jsonPayload.addProperty(CAFConstants.EVENT, eventName);

            // Set JSON as request entity
            StringEntity entity = new StringEntity(jsonPayload.toString(), StandardCharsets.UTF_8);
            httpPost.setEntity(entity);

            httpClient.execute(httpPost, response -> {
                if (response.getStatusLine().getStatusCode() == HttpStatus.SC_OK) {
                    logger.debug("download audit info for {} assets sent to author for {}", assetPaths.length, userId);
                    success.set(true);
                } else {
                    logger.error("Failed to post audit entry: {}", response.getStatusLine().getReasonPhrase());
                }
                return response;
            });
        } catch (IOException | RuntimeException e) {
            logger.error("An error occurred posting audit entry to author", e);
        }

        return success.get();
    }

    public static boolean patternMatches(String str, String regexPattern) {
        return Pattern.compile(regexPattern)
                .matcher(str)
                .matches();
    }

    public static Map<String, String> splitQueryString(String queryString) throws UnsupportedEncodingException {
        Map<String, String> query_pairs = new LinkedHashMap<>();
        if (!StringUtils.isEmpty(queryString)) {
            String[] pairs = queryString.split("&");
            for (String pair : pairs) {
                int idx = pair.indexOf("=");
                if (idx == -1) {
                    query_pairs.put(URLDecoder.decode(pair, "UTF-8"), "");
                } else {
                    query_pairs.put(URLDecoder.decode(pair.substring(0, idx), "UTF-8"), URLDecoder.decode(pair.substring(idx + 1), "UTF-8"));
                }
            }
        }
        return query_pairs;
    }

    public static HashMap<String, String> getChildTags(String parentTagPath, TagManager tagManager, Locale locale) {
        HashMap<String, String> tagsMap = new HashMap<>();

        // Get the parent tag
        Tag parentTag = tagManager.resolve(parentTagPath);

        Iterator<Tag> tagItr = parentTag.listAllSubTags();
        while (tagItr.hasNext()) {
            Tag tag = tagItr.next();
            tagsMap.put(tag.getTagID(), tag.getTitle(locale));
        }

        return tagsMap;
    }

    public static String getTypeAsString(PredicateGroup root) {
        Predicate typePredicate = root.getByName(TypePredicateEvaluator.TYPE);
        if (null != typePredicate) {
            return typePredicate.get(TypePredicateEvaluator.TYPE);
        }

        return null;
    }

    public static String formatFileSize(long bytes) {
        if (bytes < 0) {
            return "0 B"; // Handle invalid or negative numbers
        }

        String[] units = {"Bytes", "KB", "MB", "GB", "TB", "PB"};
        int factor = 1024; // Conversion factor
        int unitIndex = 0; // Index to track the unit

        double size = bytes;

        while (size >= factor && unitIndex < units.length - 1) {
            size /= factor;
            unitIndex++;
        }

        int decimalPlaces = (unitIndex >= 3) ? 1 : 0; // 1 decimal for GB or higher
        String format = "%." + decimalPlaces + "f %s";
        return String.format(format, size, units[unitIndex]);
    }

    public static ValidatedCollection validateAssetsAndGetTotalBytes(Collection<String> assetPaths, ResourceResolver userResourceResolver) {
        ValidatedCollection validated = new ValidatedCollection();
        Collection<String> validAssets = new ArrayList<>();
        Collection<String> invalidAssets = new ArrayList<>();

        long totalBytes = 0;

        if (null != assetPaths) {
            for (String assetPath : assetPaths) {
                Resource resource = userResourceResolver.getResource(assetPath);
                if (null == resource) {
                    invalidAssets.add(assetPath);
                } else {
                    boolean isValid = false;
                    Asset asset = resource.adaptTo(Asset.class);
                    if (null != asset) {
                        Rendition original = asset.getRendition(CAFConstants.ORIGINAL);
                        if (null != original) {
                            totalBytes += original.getSize();
                            isValid = true;
                            validAssets.add(assetPath);
                        }
                    }
                    if (!isValid) {
                        invalidAssets.add(assetPath);
                    }
                }
            }
        }

        validated.setValidAssetPaths(validAssets);
        validated.setInvalidAssetPaths(invalidAssets);
        validated.setTotalBytes(totalBytes);

        return validated;
    }

    public static class AzureUserCollections {
        public static AzureUserCollectionsModel GetAzureUserCollections(SlingHttpServletRequest request, SlingHttpServletResponse response, UserCollectionService userCollectionService) {
            AzureUserCollectionsModel collectionsModel;

            Session session = request.getResourceResolver().adaptTo(Session.class);
            String userId = CAFUtils.getUserIdAsEmailOrIdFromProfile(session);

            // get user's collections from Azure
            collectionsModel = userCollectionService.getUserCollections(userId, request, response);

            return collectionsModel;
        }

        public static Collection<String> GetAzureUserCollectionAssetPath(String collectionName, AzureUserCollectionsModel collectionsModel) {

            Collection<String> assetPaths = new ArrayList<>();

            if (null != collectionsModel && StringUtils.isNotEmpty(collectionName)) {

                Collection<AzureUserCollectionModel> collections = collectionsModel.getCollections();

                if (!collections.isEmpty()) {
                    // get assets from requested collection
                    for (AzureUserCollectionModel collection : collections) {
                        if (collection.getCollectionName().equalsIgnoreCase(collectionName)) {
                            assetPaths = collection.getAssetPaths();
                            break;
                        }
                    }
                }
            }

            return assetPaths;
        }

        public static String GetCollectionNameFromQueryString(SlingHttpServletRequest request) {

            String collectionName = null;
            RequestParameter rpCollectionName = request.getRequestParameter(CAFConstants.COLLECTION_NAME);
            if (null != rpCollectionName) {
                collectionName = rpCollectionName.getString();
            }

            return collectionName;
        }
    }

    public static boolean validateAccessToDownloadSingleAsset(
            String assetPath,
            User currentUser,
            UserManager serviceUserManager,
            ResourceResolver serviceResourceResolver) throws RepositoryException {

        // Create the caches externally and pass them in
        Map<String, Boolean> denyCache = new ConcurrentHashMap<>();
        Map<String, Boolean> allowCache = new ConcurrentHashMap<>();

        Session serviceUserSession = serviceResourceResolver.adaptTo(Session.class);
        if (serviceUserSession != null) {

            return CAFUtils.UserAndGroupUtils.canUserDownloadAsset(
                    assetPath, currentUser, serviceUserSession, serviceUserManager, denyCache, allowCache
            );
        }
        return false;
    }


    public static List<String> validateAccessToDownloadMultipleAssets(
            List<String> assetPaths,
            User currentUser,
            UserManager serviceUserManager,
            ResourceResolver serviceResourceResolver) throws RepositoryException {

        // Create the caches externally and pass them in
        Map<String, Boolean> denyCache = new ConcurrentHashMap<>();
        Map<String, Boolean> allowCache = new ConcurrentHashMap<>();

        List<String> adjustedAssetPaths = new ArrayList<>();

        for (String assetPath : assetPaths) {

            if (assetPath.startsWith(CAFConstants.CAF_DAM_ROOT)) {
                Session serviceUserSession = serviceResourceResolver.adaptTo(Session.class);
                if (serviceUserSession != null) {
                    boolean downloadAccessAllowed = CAFUtils.UserAndGroupUtils.canUserDownloadAsset(
                            assetPath, currentUser, serviceUserSession, serviceUserManager, denyCache, allowCache
                    );
                    if (downloadAccessAllowed) {
                        adjustedAssetPaths.add(assetPath);
                    }
                }
            }
        }

        return adjustedAssetPaths;
    }

    public static class Watermarking {

        public static Collection<SearchResultsExtendedMetadataItem> doExtended(Collection<SearchResultsExtendedMetadataItem> results, ResourceResolver userResourceResolver) {

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                if (null != serviceResourceResolver) {
                    UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);
                    if (null != serviceUserManager) {
                        User user = userResourceResolver.adaptTo(User.class);
                        if (null != user) {
                            String userId = user.getID();

                            // get all restrictions tags
                            TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);
                            Resource restrictionsParentTag = serviceResourceResolver.getResource(CAFConstants.CAF_TAGS_ROOT + "/restrictions");
                            assert tagManager != null;
                            Tag[] restrictionTags = tagManager.getTags(restrictionsParentTag);

                            // get locale
                            Locale locale = null;
                            Resource resource = userResourceResolver.getResource("/");
                            if (resource != null) {
                                Page targetPage = resource.adaptTo(Page.class);
                                if (targetPage != null) {
                                    locale = targetPage.getLanguage(true);
                                }
                            }

                            if (StringUtils.isNotEmpty(userId)) {

                                for (SearchResultsExtendedMetadataItem result : results) {

                                    // determine watermark status
                                    WatermarkInfo watermarkInfo = CAFUtils.Watermarking.getWatermarkingInfoForSingleAsset(result.getPath(), user, serviceUserManager, serviceResourceResolver);
                                    result.setWatermark_required(watermarkInfo.isWatermarkRequired());

                                    // apply labels for restrictions
                                    Collection<String> restrictions = new ArrayList<>();
                                    for (String resultRestrictionPath : result.getRestrictions()) {
                                        for (Tag restrictionTag : restrictionTags) {
                                            if (restrictionTag.getPath().equals(resultRestrictionPath)) {
                                                restrictions.add(restrictionTag.getTitle(locale));
                                                break;
                                            }
                                        }
                                    }

                                    result.setRestrictions(restrictions);
                                }
                            }
                        }
                    }
                }
            } catch (RepositoryException e) {
                logger.error("error", e);
            }

            return results;
        }

        public static WatermarkInfo getAdministrativeWatermarkingInfoForSingleAsset(
                String assetPath,
                ResourceResolver serviceResourceResolver) {

            // This cache is only for this single call
            Map<String, String> singleCallCache = new HashMap<>();
            return getWatermarkingAndRestrictionsInfoInternal(assetPath, null, null, serviceResourceResolver, singleCallCache);
        }

        public static WatermarkInfo getWatermarkingInfoForSingleAsset(
                String assetPath,
                User user,
                UserManager serviceUserManager,
                ResourceResolver serviceResourceResolver) {

            // This cache is only for this single call
            Map<String, String> singleCallCache = new HashMap<>();
            return getWatermarkingAndRestrictionsInfoInternal(assetPath, user, serviceUserManager, serviceResourceResolver, singleCallCache);
        }

        public static boolean WatermarkRequired(String requestPath, ResourceResolver userResourceResolver) {
            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
                if (null != serviceResourceResolver) {
                    requestPath = URLDecoder.decode(requestPath, StandardCharsets.UTF_8.name());
                    UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                    if (null != userManager) {
                        User user = (User) userManager.getAuthorizable(Objects.requireNonNull(userResourceResolver.getUserID()));

                        WatermarkInfo wmi = Watermarking.getWatermarkingInfoForSingleAsset(requestPath, user, userManager, serviceResourceResolver);

                        if (wmi.isWatermarkRequired()) {
                            return true;
                        }
                    }
                }
            } catch (RepositoryException | UnsupportedEncodingException e) {
                logger.error("error getting watermark info");
            }

            return false;
        }

        public static List<WatermarkInfo> getWatermarkingAndRestrictionsInfoInBatch(
                List<String> assetPaths,
                User user,
                UserManager serviceUserManager,
                ResourceResolver serviceResourceResolver) {

            // This cache is shared among all metadataNodeResources processed in this batch
            Map<String, String> sharedPropertyCache = new HashMap<>();

            List<WatermarkInfo> results = new ArrayList<>();
            for (String assetPath : assetPaths) {
                // For each resource, compute watermark info,
                // but re-use the same 'sharedPropertyCache'
                WatermarkInfo watermarkingInfo = getWatermarkingAndRestrictionsInfoInternal(
                        assetPath,
                        user,
                        serviceUserManager,
                        serviceResourceResolver,
                        sharedPropertyCache
                );

                if (null != watermarkingInfo) {
                    results.add(watermarkingInfo);
                }
            }

            return results;
        }

        private static WatermarkInfo getWatermarkingAndRestrictionsInfoInternal(
                String assetPath,
                User user,
                UserManager serviceUserManager,
                ResourceResolver serviceResourceResolver,
                Map<String, String> propertyCache) {

            WatermarkInfo returnItemObject = null;

            Resource assetResource = serviceResourceResolver.getResource(assetPath);
            if (null != assetResource) {
                Resource metadataNodeResource = assetResource.getChild(CAFConstants.JCR_CONTENT_METADATA);
                if (null != metadataNodeResource) {
                    ValueMap properties = ResourceUtil.getValueMap(metadataNodeResource);

                    try {
                        // first try getting values from the asset
                        String pagelevel = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL, String.class);
                        String imagelevel = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL, String.class);

                        String folderPath = assetResource.getParent().getPath();

                        // Check folders and use the shared cache
                        if (StringUtils.isEmpty(pagelevel) || pagelevel.equalsIgnoreCase(CAFConstants.INHERITED)) {
                            pagelevel = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL,
                                    folderPath, properties, serviceResourceResolver, propertyCache);
                        }
                        if (StringUtils.isEmpty(imagelevel) || imagelevel.equalsIgnoreCase(CAFConstants.INHERITED)) {
                            imagelevel = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL,
                                    folderPath, properties, serviceResourceResolver, propertyCache);
                        }

                        // explicitly applied user/group rules
                        String[] strUsersDoWatermark = properties.get(CAFConstants.CAF_PROPERTY_RIGHTS_WATERMARK_REQUIRED, new String[0]);
                        String[] strUsersMustNotWatermark = properties.get(CAFConstants.CAF_PROPERTY_RIGHTS_WATERMARK_NOTREQUIRED, new String[0]);

                        boolean watermarkExplicitlyNotRequired = watermarkExplicitlyNotRequired(user, strUsersMustNotWatermark, serviceUserManager);
                        boolean watermarkExplicitlyRequired = watermarkExplicitlyRequired(user, strUsersDoWatermark, serviceUserManager);

                        boolean watermarkRequired = false;
                        if (watermarkExplicitlyNotRequired) {
                            watermarkRequired = false;
                        } else if (watermarkExplicitlyRequired) {
                            watermarkRequired = true;
                        } else if ("yes".equalsIgnoreCase(pagelevel) || "yes".equalsIgnoreCase(imagelevel)) {
                            watermarkRequired = true;
                        }

                        // prepare response object
                        returnItemObject = new WatermarkInfo();
                        returnItemObject.setAssetPath(assetPath);
                        returnItemObject.setWatermarkRequired(watermarkRequired);
                        returnItemObject.setPagelevel(pagelevel);
                        returnItemObject.setImagelevel(imagelevel);

                        if (watermarkRequired) {
                            // get additional watermarking metadata
                            String pagelevelPageNumbers = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL_PAGENUMBERS, String.class);
                            String imagelevelFileTypes = "";
                            String[] imagelevelFileTypesArray = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL_FILETYPES, String[].class);
                            String imagelevelPageNumbers = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL_PAGENUMBERS, String.class);
                            String wmFormattingText = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_TEXT, String.class);
                            String wmFormattingStyle = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_STYLE, String.class);
                            String wmFormattingWeight = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_WEIGHT, String.class);
                            String wmFormattingFontStyle = properties.get(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_FONT_STYLE, String.class);

                            // get and set created date from the original rendition
                            Asset asset = assetResource.adaptTo(Asset.class);
                            if (null != asset) {
                                Rendition originalRendition = asset.getRendition(DamConstants.ORIGINAL_FILE);
                                if (null != originalRendition) {
                                    ValueMap renditionProperties = originalRendition.getValueMap();
                                    Calendar renditionCreatedDate = renditionProperties.get(JcrConstants.JCR_CREATED, Calendar.class);
                                    if (null != renditionCreatedDate) {
                                        returnItemObject.setRenditionCreatedDate(renditionCreatedDate.getTime());
                                    }
                                }
                            }

                            // get and set metadata modified date
                            Resource jcrContentNodeResource = assetResource.getChild(JcrConstants.JCR_CONTENT);
                            if (null != jcrContentNodeResource) {
                                ValueMap jcrContentProperties = ResourceUtil.getValueMap(jcrContentNodeResource);
                                if (jcrContentProperties.containsKey(JcrConstants.JCR_LASTMODIFIED)) {
                                    Calendar lastModifiedDate = jcrContentProperties.get(JcrConstants.JCR_LASTMODIFIED, Calendar.class);
                                    if (null != lastModifiedDate) {
                                        returnItemObject.setMetadataModifiedDate(lastModifiedDate.getTime());
                                    }
                                }
                            }

                            if (null != imagelevelFileTypesArray) {
                                for (String fileType : imagelevelFileTypesArray) {
                                    if (StringUtils.isNotEmpty(imagelevelFileTypes)) {
                                        imagelevelFileTypes += ",";
                                    }
                                    imagelevelFileTypes += fileType;
                                }
                            }
                            if (StringUtils.isEmpty(pagelevelPageNumbers) || pagelevelPageNumbers.equalsIgnoreCase(CAFConstants.INHERITED)) {
                                pagelevelPageNumbers = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL_PAGENUMBERS,
                                        folderPath, properties, serviceResourceResolver, propertyCache);
                            }

                            if (StringUtils.isEmpty(imagelevelPageNumbers) || imagelevelPageNumbers.equalsIgnoreCase(CAFConstants.INHERITED)) {
                                imagelevelPageNumbers = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL_PAGENUMBERS,
                                        folderPath, properties, serviceResourceResolver, propertyCache);
                            }
                            if (StringUtils.isEmpty(wmFormattingText) || wmFormattingText.equalsIgnoreCase(CAFConstants.INHERITED)) {
                                wmFormattingText = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_TEXT,
                                        folderPath, properties, serviceResourceResolver, propertyCache);
                            }
                            if (StringUtils.isEmpty(wmFormattingStyle) || wmFormattingStyle.equalsIgnoreCase(CAFConstants.INHERITED)) {
                                wmFormattingStyle = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_STYLE,
                                        folderPath, properties, serviceResourceResolver, propertyCache);
                            }
                            if (StringUtils.isEmpty(wmFormattingWeight) || wmFormattingWeight.equalsIgnoreCase(CAFConstants.INHERITED)) {
                                wmFormattingWeight = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_WEIGHT,
                                        folderPath, properties, serviceResourceResolver, propertyCache);
                            }
                            if (StringUtils.isEmpty(wmFormattingFontStyle) || wmFormattingFontStyle.equalsIgnoreCase(CAFConstants.INHERITED)) {
                                wmFormattingFontStyle = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_FONT_STYLE,
                                        folderPath, properties, serviceResourceResolver, propertyCache);
                            }

                            returnItemObject.setPagelevelPageNumbers(pagelevelPageNumbers);
                            returnItemObject.setImagelevelFileTypes(imagelevelFileTypes);
                            returnItemObject.setImagelevelPageNumbers(imagelevelPageNumbers);
                            returnItemObject.setFormattingText(wmFormattingText);
                            returnItemObject.setFormattingStyle(wmFormattingStyle);
                            returnItemObject.setFormattingWeight(wmFormattingWeight);
                            returnItemObject.setFormattingFontStyle(wmFormattingFontStyle);

                            // set renditionPathToWatermark as largest png or jpg rendition, for .ai and .psd
                            if (assetPath.toLowerCase().endsWith(".psd") || assetPath.toLowerCase().endsWith(".eps") || assetPath.toLowerCase().endsWith(".ai")) {
                                returnItemObject.setRenditionPathToWatermark(adjustForPsdAndEpsAndAi(assetResource));
                            }
                        }

                        String restrictions = properties.get(CAFConstants.CAF_PROPERTY_RESTRICTIONS, String.class);
                        if (StringUtils.isEmpty(restrictions) || restrictions.equalsIgnoreCase(CAFConstants.INHERITED)) {
                            restrictions = getStringFromParentFoldersCached(CAFConstants.CAF_PROPERTY_RESTRICTIONS,
                                    folderPath, properties, serviceResourceResolver, propertyCache);
                        }
                        returnItemObject.setRestrictions(restrictions);

                    } catch (RepositoryException e) {
                        logger.error("Error retrieving watermark info for assetPath: {}", assetPath, e);
                    }
                }
            }

            return returnItemObject;
        }

        private static boolean watermarkExplicitlyNotRequired(User user, String[] strUsersMustNotWatermark, UserManager serviceUserManager) throws RepositoryException {
            boolean appliesToUser;

            if (null == user) {
                return false;
            }

            // FIRST, determine if the user with this email address applies to the no-watermark set of users/groups. If so, return false to allow without a watermark
            for (String strAuthorizableMustNotWatermark : strUsersMustNotWatermark) {

                Authorizable authorizableMustNotWatermark = serviceUserManager.getAuthorizable(strAuthorizableMustNotWatermark);
                if (null != authorizableMustNotWatermark) {
                    if (!authorizableMustNotWatermark.isGroup() && authorizableMustNotWatermark.getID().equalsIgnoreCase(user.getID())) {
                        return true;
                    }

                    // direct group membership check
                    appliesToUser = recursivelyCheckChildGroups(authorizableMustNotWatermark, user);

                    if (appliesToUser) {
                        return true;
                    }
                }
            }

            return false;
        }

        private static boolean watermarkExplicitlyRequired(User user, String[] strUsersDoWatermark, UserManager serviceUserManager) throws RepositoryException {
            boolean appliesToUser;

            if (null == user) {
                return false;
            }

            // FIRST, determine if the user with this email address applies to the no-watermark set of users/groups. If so, return false to allow without a watermark
            for (String strAuthorizableDoWatermark : strUsersDoWatermark) {

                Authorizable authorizableDoWatermark = serviceUserManager.getAuthorizable(strAuthorizableDoWatermark);
                if (null != authorizableDoWatermark) {
                    if (!authorizableDoWatermark.isGroup() && authorizableDoWatermark.getID().equalsIgnoreCase(user.getID())) {
                        return true;
                    }

                    // direct group membership check
                    appliesToUser = recursivelyCheckChildGroups(authorizableDoWatermark, user);

                    if (appliesToUser) {
                        return true;
                    }
                }
            }

            return false;
        }

        private static boolean recursivelyCheckChildGroups(Authorizable authorizableToCheck, Authorizable user) throws RepositoryException {
            boolean appliesToUser = false;

            if (authorizableToCheck.isGroup()) {
                Group groupToCheck = (Group) authorizableToCheck;

                if (UserAndGroupUtils.recursiveIsMember(groupToCheck, user)) { //groupToCheck.isMember(user)) {
                    return true;
                }
            }

            return appliesToUser;
        }

        private static String getStringFromParentFoldersCached(String propertyName, String folderPath, ValueMap properties,
                                                               ResourceResolver serviceResourceResolver, Map<String, String> propertyCache) throws RepositoryException {
            String cacheKey = propertyName + "|" + folderPath;
            if (propertyCache.containsKey(cacheKey)) {
                return propertyCache.get(cacheKey);
            }

            String result = getStringFromParentFolders(propertyName, folderPath, properties, serviceResourceResolver);
            propertyCache.put(cacheKey, result);
            return result;
        }

        private static String getStringFromParentFolders(String propertyName, String folderPath, ValueMap properties, ResourceResolver serviceResourceResolver) throws RepositoryException {
            String propertyValue = "";

            try {
                String[] propertyValues = (String[]) properties.get(propertyName);
                if (propertyValues != null) {
                    for (String str : propertyValues) {
                        if (!StringUtils.isEmpty(str)) {
                            str = str.replaceAll(",", CAFConstants.STRING_DELIMITER_LEVEL_1);
                            if (!StringUtils.isEmpty(propertyValue)) {
                                propertyValue += ",";
                            }
                            propertyValue += str;
                        }
                    }
                }
            } catch (ClassCastException ignored) {
            }

            if (StringUtils.isEmpty(propertyValue)) {
                propertyValue = properties.get(propertyName, "");
            }

            // If propertyValue is set and not 'inherit', return it
            if (!StringUtils.isEmpty(propertyValue) &&
                    !propertyValue.equalsIgnoreCase("inherit") &&
                    !propertyValue.equalsIgnoreCase("inherited")) {
                return propertyValue;
            }

            // If value is empty or 'inherit', we need to traverse parent folders
            while (!folderPath.equals("")) {
                Resource folderNodeResource = serviceResourceResolver.getResource(folderPath);
                if (folderNodeResource != null) {
                    String resourceType = folderNodeResource.getResourceType();
                    if (JcrResourceConstants.NT_SLING_ORDERED_FOLDER.equals(resourceType) ||
                            JcrResourceConstants.NT_SLING_FOLDER.equals(resourceType)) {

                        Resource folderMetadataNodeResource = serviceResourceResolver.getResource(folderPath + "/" + CAFConstants.JCR_CONTENT_METADATA);
                        if (folderMetadataNodeResource != null) {
                            Node folderMetadataNode = folderMetadataNodeResource.adaptTo(Node.class);
                            if (folderMetadataNode != null && folderMetadataNode.hasProperty(propertyName)) {
                                Property property = folderMetadataNode.getProperty(propertyName);
                                if (property.isMultiple() && property.getValues() != null) {
                                    StringBuilder builder = new StringBuilder();
                                    for (Value value : property.getValues()) {
                                        String str = value.getString();
                                        if (!StringUtils.isEmpty(str)) {
                                            if (builder.length() > 0) {
                                                builder.append(",");
                                            }
                                            builder.append(str);
                                        }
                                    }
                                    return builder.toString();
                                } else {
                                    return property.getString();
                                }
                            }
                        }
                    }

                    Resource parentNodeResource = folderNodeResource.getParent();
                    if (parentNodeResource == null || parentNodeResource.getPath().equals(CAFConstants.CAF_DAM_ROOT)) {
                        folderPath = "";
                    } else {
                        folderPath = parentNodeResource.getPath();
                    }
                } else {
                    // If folderNodeResource is null, break out
                    folderPath = "";
                }
            }

            return propertyValue;
        }

        private static String adjustForPsdAndEpsAndAi(Resource assetResource) {

            String renditionPath = assetResource.getPath();

            Asset asset = assetResource.adaptTo(Asset.class);
            if (null != asset) {
                Iterator<? extends Rendition> renditionList = asset.listRenditions();
                long max = 0;
                while (renditionList.hasNext()) {
                    Rendition rendition = renditionList.next();
                    if (rendition.getMimeType().toLowerCase().contains("/png")
                            || rendition.getMimeType().toLowerCase().contains("/jp")) {
                        long size = rendition.getSize();
                        if (size > max) {
                            max = size;
                            renditionPath = rendition.getPath();
                        }
                    }
                }
            }

            return renditionPath;
        }
    }

    public static String getStringFromValueMapStringArray(ValueMap valueMap, String propertyName) {
        String value = null;

        String[] values = (String[]) valueMap.get(propertyName);
        if (null != values && values.length > 0) {
            value = values[0];
        }

        return value;
    }

    public static LinkedHashMap<String, String> reverseLinkedHashMap(LinkedHashMap<String, String> in) {
        if (in == null)
            return null;
        LinkedHashMap<String, String> m = new LinkedHashMap<String, String>();
        List<String> keys = new ArrayList<String>(in.keySet());
        List<String> values = new ArrayList<String>(in.values());
        for (int i = in.size() - 1; i >= 0; i--)
            m.put(keys.get(i), values.get(i));
        return m;
    }

    public static SortedMap<String, String> reverseSortedHashMap(SortedMap<String, String> treeMap) {
        SortedMap<String, String> reverseOrderedMap = new TreeMap<>();

        for (String key : treeMap.keySet()) {
            reverseOrderedMap.put(treeMap.get(key), key);
        }

        return reverseOrderedMap;
    }

    public static List<NameValuePair> addParams(List<NameValuePair> urlParameters, String key, String value) {

        urlParameters.add(new BasicNameValuePair(key, value));

        return urlParameters;
    }

    public static String getTagIdFromTagPath(String tagPath, TagManager tagManager) {

        if (tagPath.startsWith("/content/cq:tags")) {
            Tag tag = tagManager.resolve(tagPath);
            if (null != tag) {
                return tag.getTagID();
            }
        }

        return tagPath;
    }

    public static String getUserIdAsEmailOrIdFromProfile(Session session) {
        String userId = null;
        try {
            if (session != null) {
                UserManager userManager = AccessControlUtil.getUserManager(session);
                if (userManager != null) {
                    final User currentUser = (User) userManager.getAuthorizable(session.getUserID());
                    assert currentUser != null;
                    if (currentUser.hasProperty("profile/email")) {
                        userId = currentUser.getProperty("profile/email")[0].getString();
                    } else {
                        userId = currentUser.getID();
                    }
                }
            }
        } catch (RepositoryException e) {
            logger.error("Exception occurred in getUserIdAsEmailOrIdFromProfile {})", ExceptionUtils.getStackTrace(e));
        }

        return userId;
    }

    public static String getAdministrativeUserIdAsEmailOrIdFromProfile(Session userSession) {
        String userId = null;

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
            if (null != serviceResourceResolver) {
                if (userSession != null) {
                    UserManager serviceUserManager = serviceResourceResolver.adaptTo(UserManager.class);
                    if (serviceUserManager != null) {
                        final User currentUser = (User) serviceUserManager.getAuthorizable(userSession.getUserID());
                        assert currentUser != null;
                        if (currentUser.hasProperty("profile/email")) {
                            userId = currentUser.getProperty("profile/email")[0].getString();
                        } else {
                            userId = currentUser.getID();
                        }
                    }
                }
            }
        } catch (RepositoryException e) {
            logger.error("Exception occurred in getAdministrativeUserIdAsEmailOrIdFromProfile {})", ExceptionUtils.getStackTrace(e));
        }

        return userId;
    }

    public static String getUserRegistrationUGCNode(String email, String site, Session session) {

        String nodePath = null;

        // check if a node exists for this user already
        String queryString = "SELECT * FROM [nt:unstructured] AS node " +
                "WHERE ISDESCENDANTNODE(node, \"/content/usergenerated/registrations\") " +
                "AND [site] = \"" + site + "\" " +
                "AND [email] = \"" + email.replaceAll("'", "''") + "\" ";

        logger.debug("QueryString {}", queryString);

        try {
            QueryManager queryManager = session.getWorkspace().getQueryManager();
            Query query = queryManager.createQuery(queryString, Query.JCR_SQL2);
            QueryResult result = query.execute();
            RowIterator rows = result.getRows();

            while (rows.hasNext()) {
                nodePath = ((Row) rows.next()).getValue(JcrConstants.JCR_PATH).getString();
            }

        } catch (RepositoryException e) {
            String err = "error determining if this account already exists";
            logger.error(err, ExceptionUtils.getStackTrace(e));
        }

        return nodePath;
    }

    public static String getFolderThumbnailUrl(Resource assetResource) {
        String thumbnail = "";
        Resource manualThumbnailResource = assetResource.getChild("jcr:content/manualThumbnail.jpg");
        if (null != manualThumbnailResource) {
            thumbnail = assetResource.getPath() + "/_jcr_content/manualThumbnail.jpg";
        } else {
            thumbnail = CAFConstants.CAF_PLACEHOLDER_IMAGE_FOLDER_THUMBNAILS;
        }

        return thumbnail;
    }

    public static boolean isNumeric(String strNum) {
        if (strNum == null) {
            return false;
        }
        try {
            Double.parseDouble(strNum);
        } catch (NumberFormatException nfe) {
            return false;
        }
        return true;
    }

    public static Locale getLocaleFromRequest(SlingHttpServletRequest request) {
        return getLocaleFromUri(request.getRequestURI());
    }

    public static Locale getLocaleFromUri(String uri) {
        Locale locale = null;
        try {
            uri = uri.replaceAll(CAFConstants.CONTENT_ROOT, "").replaceAll(".html", "");
            String[] uriParts = uri.split("/");
            locale = Locale.forLanguageTag(uriParts[1]);
        } catch (PatternSyntaxException e) {
            return null;
        }

        return locale;
    }

    public static boolean CheckAEMURL(String relativeUrl, Externalizer externalizer, RunModesConfig runModesConfig, ResourceResolver serviceResourceResolver) {

        try {
            String _url;
            if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
                _url = externalizer.authorLink(serviceResourceResolver, CAFConstants.BACKSLASH);
            } else {
                _url = externalizer.publishLink(serviceResourceResolver, CAFConstants.BACKSLASH);
            }

            URL url = new URL(StringUtils.substringBeforeLast(_url, CAFConstants.BACKSLASH) + relativeUrl);
            HttpURLConnection httpURLConnection = (HttpURLConnection) url.openConnection();
            httpURLConnection.setRequestMethod("HEAD"); // Only check headers to avoid downloading
            httpURLConnection.connect();

            int responseCode = httpURLConnection.getResponseCode();
            return responseCode == HttpURLConnection.HTTP_OK;
        } catch (IOException ignored) {
        }

        return false;
    }

    public static boolean CheckExternalURL(String abosluteUrl) {

        try {
            URL url = new URL(abosluteUrl);
            HttpURLConnection httpURLConnection = (HttpURLConnection) url.openConnection();
            httpURLConnection.setRequestMethod("HEAD"); // Only check headers to avoid downloading
            httpURLConnection.connect();

            int responseCode = httpURLConnection.getResponseCode();
            return responseCode == HttpURLConnection.HTTP_OK;
        } catch (IOException ignored) {
        }

        return false;
    }

    public static JsonObject getPrimaryAssetMetadata(com.day.cq.dam.api.Asset asset) {
        JsonObject metadata = null;
        if (null != asset) {

            // admin resolver needed to use the tags api
            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

                metadata = new JsonObject();

                CAFUtils.getStringArrayOrNull(metadata, "studio", CAFConstants.CAF_PROPERTY_STUDIO, asset, serviceResourceResolver);
                CAFUtils.getStringArrayOrNull(metadata, "ipFamily", CAFConstants.CAF_PROPERTY_IPFAMILY, asset, serviceResourceResolver);
                CAFUtils.getStringArrayOrNull(metadata, "property", CAFConstants.CAF_PROPERTY_PROPERTY, asset, serviceResourceResolver);
                CAFUtils.getStringArrayOrNull(metadata, "assetCategory", CAFConstants.CAF_PROPERTY_ASSET_CATEGORY, asset, serviceResourceResolver);
                CAFUtils.getStringArrayOrNull(metadata, "assetType", CAFConstants.CAF_PROPERTY_ASSET_TYPE, asset, serviceResourceResolver);

                metadata.addProperty("assetPath", asset.getPath());

                // file name and size
                String fileName = "";
                long fileSize = -1;
                com.day.cq.dam.api.Rendition original = asset.getOriginal();
                if (null != original) {
                    fileName = asset.getName();
                    fileSize = original.getSize();
                }
                metadata.addProperty("fileName", fileName);
                metadata.addProperty("fileSize", fileSize);

                // file type
                String format = asset.getMetadataValue(DamConstants.DC_FORMAT);
                if (StringUtils.isEmpty(format)) {
                    format = "";
                }
                metadata.addProperty("fileType", format);
            }
        }

        return metadata;
    }

    public static void getStringArrayOrNull(JsonObject metadata, String keyName, String propertyName, com.day.cq.dam.api.Asset asset, ResourceResolver serviceResourceResolver) {
        String value = CAFUtils.getTagLabels(propertyName, asset, serviceResourceResolver);
        if (StringUtils.isNotEmpty(value)) {
            String[] values = value.split("\\|");
            JsonArray jsonArray = new JsonArray();
            for (String _val : values) {
                jsonArray.add(new JsonPrimitive(_val));
            }
            metadata.add(keyName, jsonArray);
        } else {
            metadata.add(keyName, null);
        }
    }

    public static String getTagLabels(String metadataField, com.day.cq.dam.api.Asset asset, ResourceResolver serviceResourceResolver) {
        String tagLabels = "";

        String tagIds = asset.getMetadataValue(metadataField);
        if (StringUtils.isNotEmpty(tagIds)) {
            TagManager tm = serviceResourceResolver.adaptTo(TagManager.class);
            if (null != tm) {
                for (String singleTagId : tagIds.split(",")) {
                    Tag tag = tm.resolve(singleTagId.trim());
                    if (null != tag) {
                        if (StringUtils.isNotEmpty(tagLabels)) {
                            tagLabels += "|";
                        }
                        tagLabels += tag.getTitle();
                    }
                }
            }
        }

        return tagLabels;
    }

    public static boolean isFromHomePage(HttpServletRequest request) {
        List<String> homePages = new ArrayList<>();
        homePages.add("/en.html");
        homePages.add("/de.html");
        homePages.add("/fr.html");
        homePages.add("/it.html");
        homePages.add("/ko_kr.html");
        homePages.add("/it.html");
        homePages.add("/ja.html");
        homePages.add("/pt_br.html");
        homePages.add("/es.html");
        homePages.add("/es_la.html");
        homePages.add("/zh_cn.html");
        homePages.add("/zh_tw.html");

        String currentPage = request.getPathInfo();
        for (String homePage : homePages) {
            if (currentPage.endsWith(homePage)) {
                return true;
            }
        }
        return false;
    }

    public static class UserAndGroupUtils {
        /**
         * Resolves the current AEM user's email address from the user profile.
         */
        public static String ResolveUserEmail(SlingHttpServletRequest request) {
            String email = StringUtils.EMPTY;

            try {
                ResourceResolver resolver = request.getResourceResolver();
                String userId = resolver.getUserID();
                UserManager userManager = resolver.adaptTo(UserManager.class);
                if (userManager != null) {
                    User user = (User) userManager.getAuthorizable(userId);
                    if (user != null) {
                        if (user.hasProperty(CAFConstants.PROFILE_EMAIL)) {
                            Value[] valEmail = user.getProperty(CAFConstants.PROFILE_EMAIL);
                            if (valEmail != null && valEmail.length > 0) {
                                email = valEmail[0].getString();
                            } else {
                                email = userId;
                            }
                        } else {
                            email = userId;
                        }
                    }
                }
            } catch (Exception e) {
                logger.warn("Could not resolve user email", e);
            }

            return email;
        }

        public static String addUserOrGroupToGroup(String userOrGroupName, String groupName, ResourceResolver serviceResourceResolver, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);
            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

            if (null != session && null != userManager) {
                User user = (User) userManager.getAuthorizable(userOrGroupName);
                if (null != user) {
                    Group group = (Group) userManager.getAuthorizable(groupName);
                    if (null != group) {
                        if (recursiveIsMember(group, user)) { //group.isMember(user)) {
                            response = userOrGroupName + " already exists on group " + groupName + ", no action taken";
                            logger.info(response);
                        } else {
                            group.addMember(user);
                            session.refresh(true);
                            session.save();

                            response = userOrGroupName + " added to group " + groupName;
                            logger.info(response);

                            if (isAuthor) {
                                ReplicationOptions replicationOptions = new ReplicationOptions();
                                replicationOptions.setSynchronous(false);

                                replicator.replicate(session, ReplicationActionType.ACTIVATE, group.getPath(), replicationOptions);

                                response += "; group " + groupName + " replicated";
                                logger.info("group " + groupName + " replicated");
                            }
                        }
                    }
                }
            }

            return response;
        }

        public static String deleteUserOrGroup(String userOrGroupName, ResourceResolver serviceResourceResolver, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);
            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

            if (null != session && null != userManager) {
                User user = (User) userManager.getAuthorizable(userOrGroupName);
                if (null == user) {
                    response = userOrGroupName + " not found. no action taken";
                    logger.info(response);
                } else {
                    if (isAuthor) {
                        ReplicationOptions replicationOptions = new ReplicationOptions();
                        replicationOptions.setSynchronous(false);

                        replicator.replicate(session, ReplicationActionType.DEACTIVATE, user.getPath(), replicationOptions);

                        response = user.getPath() + " deactivated";
                        logger.info(response);
                    }

                    user.remove();
                    session.refresh(true);
                    session.save();

                    response += "; " + userOrGroupName + " deleted";
                    logger.info("{} deleted", userOrGroupName);
                }
            }

            return response;
        }

        public static String deleteNode(String path, ResourceResolver serviceResourceResolver, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);

            if (null != session) {
                if (!session.nodeExists(path)) {
                    response = "node " + path + " does not exist. no action taken";
                } else {
                    Node node = session.getNode(path);
                    if (null == node) {
                        response = "node " + path + " is null. no action taken";

                    } else {
                        if (isAuthor) {
                            replicator.replicate(session, ReplicationActionType.DEACTIVATE, path);

                            response = path + " deactivated";
                            logger.info(response);
                        }

                        node.remove();
                        session.refresh(true);
                        session.save();

                        response += "; " + path + " deleted";
                    }
                }
            }

            logger.info(response);

            return response;
        }

        public static String moveNode(String pathFrom, String pathTo, ResourceResolver serviceResourceResolver, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);

            if (null != session) {
                if (!session.nodeExists(pathFrom)) {
                    response = "node " + pathFrom + " does not exist. no action taken";
                } else {
                    Node node = session.getNode(pathFrom);
                    if (null == node) {
                        response = "node " + pathFrom + " is null. no action taken";

                    } else {
                        if (isAuthor) {
                            replicator.replicate(session, ReplicationActionType.DEACTIVATE, pathFrom);

                            response = pathFrom + " deactivated";
                            logger.info(response);
                        }

                        // create destination path if needed
                        String[] parts = StringUtils.substringBeforeLast(pathTo, "/").split("/");
                        StringBuilder _path = new StringBuilder();
                        for (String part : parts) {
                            if (!StringUtils.isEmpty(part)) {
                                _path.append("/").append(part);
                                if (!session.nodeExists(String.valueOf(_path))) {
                                    JcrUtil.createPath(String.valueOf(_path), JcrResourceConstants.NT_SLING_FOLDER, session);
                                    session.save();
                                }
                            }
                        }

                        session.move(pathFrom, pathTo);
                        session.refresh(true);
                        session.save();

                        response += "; asset moved from " + pathFrom + " to " + pathTo;

                        if (isAuthor) {
                            replicator.replicate(session, ReplicationActionType.ACTIVATE, pathTo);
                            response += "; asset replicated";
                        }
                    }
                }
            }

            logger.info(response);

            return response;
        }

        public static String deleteProperty(String path, String propertyName, ResourceResolver serviceResourceResolver, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);

            if (null != session) {
                if (!session.nodeExists(path)) {
                    response = "node " + path + " does not exist. no action taken";
                } else {
                    Node node = session.getNode(path);
                    if (null == node) {
                        response = "node " + path + " is null. no action taken";

                    } else {
                        if (isAuthor) {
                            replicator.replicate(session, ReplicationActionType.DEACTIVATE, path);

                            response = path + " deactivated";
                            logger.info(response);
                        }

                        node.setProperty(propertyName, (Value) null);
                        session.refresh(true);
                        session.save();

                        response += "; property " + propertyName + " removed from node " + path;

                        if (isAuthor) {
                            replicator.replicate(session, ReplicationActionType.ACTIVATE, path);
                            response += "; asset replicated";
                        }
                    }
                }
            }

            logger.info(response);

            return response;
        }

        public static String removeUserOrGroupFromGroup(String userOrGroupName, String groupName, ResourceResolver serviceResourceResolver, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);
            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

            if (null != session && null != userManager) {
                User user = (User) userManager.getAuthorizable(userOrGroupName);
                if (null != user) {
                    Group group = (Group) userManager.getAuthorizable(groupName);
                    if (null != group) {
                        if (!recursiveIsMember(group, user)) {  //!group.isMember(user)) {
                            response = userOrGroupName + " not found in group " + groupName + ", no action taken";
                            logger.info(response);
                        } else {
                            group.removeMember(user);
                            session.refresh(true);
                            session.save();

                            response = userOrGroupName + " removed from group " + groupName;
                            logger.info(response);

                            if (isAuthor) {
                                ReplicationOptions replicationOptions = new ReplicationOptions();
                                replicationOptions.setSynchronous(false);

                                replicator.replicate(session, ReplicationActionType.ACTIVATE, group.getPath(), replicationOptions);

                                response += "; " + group.getPath() + " activated";
                                logger.info(group.getPath() + " activated");
                            }
                        }
                    }
                }
            }

            return response;
        }

        public static String activateOrDeactivateAuthorizable(String authorizableId, ResourceResolver serviceResourceResolver, String action, Replicator replicator) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);
            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

            if (null != session && null != userManager) {

                Authorizable authorizable = userManager.getAuthorizable(authorizableId);

                if (null == authorizable) {
                    response = "user or group not found";
                } else {
                    String path = authorizable.getPath();

                    if (action.equalsIgnoreCase("deactivate")) {
                        replicator.replicate(session, ReplicationActionType.DEACTIVATE, authorizable.getPath());
                        response = "authorizable " + authorizableId + " with path " + path + " deactivated";
                    } else {
                        replicator.replicate(session, ReplicationActionType.ACTIVATE, authorizable.getPath());
                        response = "authorizable " + authorizableId + " with path " + path + " activated";
                    }
                }
            }

            logger.debug(response);

            return response;
        }

        public static String addremoveCUGonPropertyFolder(String folderPath, String cugToApplyName, ResourceResolver serviceResourceResolver, boolean add, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {
            return addremoveCUGonPropertyFolder(folderPath, cugToApplyName, serviceResourceResolver, add, isAuthor, replicator, false);
        }

        public static String addremoveCUGonPropertyFolder(String folderPath, String cugToApplyName, ResourceResolver serviceResourceResolver, boolean add, boolean isAuthor, Replicator replicator, boolean removeAll) throws RepositoryException, ReplicationException {

            String response = "";

            Session session = serviceResourceResolver.adaptTo(Session.class);

            if (null != session) {

                Node folderNode = session.getNode(folderPath);
                if (null != folderNode
                        && (folderNode.isNodeType(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                        || folderNode.isNodeType(JcrResourceConstants.NT_SLING_FOLDER))) {

                    // check CUGs to see if it's already there on the property folder
                    boolean cugApplied = false;

                    AccessControlManager accessControlManager = session.getAccessControlManager();
                    PrincipalSetPolicy policy = null; // cug policies are "PrincipalSetPolicies"
                    AccessControlPolicy[] policies = accessControlManager.getPolicies(folderPath);
                    boolean hasCUGPolicy = false;

                    // determine if the cug exists in a policy already
                    for (AccessControlPolicy plc : policies) {
                        if (plc instanceof PrincipalSetPolicy) {
                            policy = (PrincipalSetPolicy) plc;
                            hasCUGPolicy = true;
                            for (Principal cug : policy.getPrincipals()) {
                                if (cug.getName().equals(cugToApplyName)) {
                                    cugApplied = true;
                                    break;
                                }
                            }
                        }
                    }

                    // add property CUG if it is not already added
                    if (add) {
                        if (!cugApplied) {
                            if (hasCUGPolicy) { // use existing policy
                                addCUGtoPolicy(policy, cugToApplyName, accessControlManager, folderPath, serviceResourceResolver, isAuthor, replicator);

                                cugApplied = true;

                                response = CAFConstants.LOG_PREFIX_PROGRESS + "CUG " + cugToApplyName + " added to property folder " + folderPath + " via the existing CUG policy";
                            }

                            // create a new policy
                            if (!cugApplied) {
                                AccessControlPolicyIterator itApplicable = accessControlManager.getApplicablePolicies(folderPath);
                                while (itApplicable.hasNext()) {
                                    AccessControlPolicy plc = itApplicable.nextAccessControlPolicy();
                                    if (plc instanceof PrincipalSetPolicy) {
                                        policy = (PrincipalSetPolicy) plc;

                                        addCUGtoPolicy(policy, cugToApplyName, accessControlManager, folderPath, serviceResourceResolver, isAuthor, replicator);

                                        response = CAFConstants.LOG_PREFIX_PROGRESS + "CUG " + cugToApplyName + " added to property folder " + folderPath + " via a newly created CUG policy " + policy;

                                        break;
                                    }
                                }
                            }
                        }
                    }

                    // remove property CUG if it is already added
                    else if (cugApplied || removeAll) {

                        if (!removeAll) {
                            removeCUGfromPolicy(policy, cugToApplyName, accessControlManager, folderPath, session, isAuthor, replicator);

                            response = CAFConstants.LOG_PREFIX_PROGRESS + "CUG " + cugToApplyName + " removed from property folder " + folderPath + " via existing policy " + policy;
                        }

                        if (!hasCUGPolicy) {
                            response = "no CUG policy exists on folder " + folderPath + ". exiting";
                            logger.debug(response);
                        } else {

                            if (policy.getPrincipals().isEmpty() || removeAll) {
                                accessControlManager.removePolicy(folderPath, policy);
                                session.refresh(true);
                                session.save();

                                if (isAuthor) {
                                    replicator.replicate(session, ReplicationActionType.ACTIVATE, folderPath);
                                }

                                if (removeAll) {
                                    response = "forcefully removed and effectively deactivated entire CUG policy for folder " + folderPath;
                                    logger.info(response);
                                } else {
                                    logger.info("no CUGs remain on policy for folder {}. deactivated and removed policy and policy node.", folderPath);
                                }
                            }
                        }
                    }
                }
            }

            // commented by WB as this is no longer in use
            // ensure that the propertyCUG has the folder path in its metadata.
            // Used during searches to narrow the search scope for performance purposes.
            if (!cugToApplyName.equals(CAFConstants.CAF_DEFAULT_SSO_GROUP_ID)) {
                //ensurePropertyFolderPathOnPropertyCUG(folderPath, cugToApply, serviceResourceResolver);
            }

            logger.debug(response);

            return response;
        }

        public static void addCUGtoPolicy(PrincipalSetPolicy policy, String cugName, AccessControlManager accessControlManager, String folderPath, ResourceResolver serviceResourceResolver, boolean doReplication, Replicator replicator) throws RepositoryException, ReplicationException {
            Session session = serviceResourceResolver.adaptTo(Session.class);

            policy.addPrincipals(new PrincipalImpl(cugName));
            accessControlManager.setPolicy(folderPath, policy);

            assert session != null;
            session.refresh(true);
            session.save();

            if (doReplication) {
                ReplicationOptions replicationOptions = new ReplicationOptions();
                replicationOptions.setSynchronous(false);

                replicator.replicate(session, ReplicationActionType.ACTIVATE, folderPath, replicationOptions);
            }

        }

        public static void removeCUGfromPolicy(PrincipalSetPolicy policy, String cugName, AccessControlManager accessControlManager, String folderPath, Session session, boolean isAuthor, Replicator replicator) throws RepositoryException, ReplicationException {
            policy.removePrincipals(new PrincipalImpl(cugName));
            accessControlManager.setPolicy(folderPath, policy);

            session.refresh(true);
            session.save();

            if (isAuthor) {
                ReplicationOptions replicationOptions = new ReplicationOptions();
                replicationOptions.setSynchronous(false);

                replicator.replicate(session, ReplicationActionType.ACTIVATE, folderPath, replicationOptions);
            }
        }

        public static List<String> recursivelyListGroups(Authorizable userOrGroup) throws RepositoryException {

            List<String> groupsList = new ArrayList<>();
            Iterator<Group> groups = userOrGroup.memberOf();

            while (groups.hasNext()) {

                Group group = groups.next();

                boolean skipOmitted = false;
                for (String omittedGroup : CAFUtils.groupsAlwaysOmittedFromRecursion()) {
                    if (omittedGroup.equalsIgnoreCase(group.getID())) {
                        skipOmitted = true;
                        break;
                    }
                }

                if (!skipOmitted) {

                    groupsList.add(group.getID());
                }
            }

            return groupsList;
        }

        public static List<String> recursivelyListGroupMembers(Group group) throws RepositoryException {

            List<String> groupMembers = new ArrayList<>();

            Iterator<Authorizable> members = group.getMembers();

            while (members.hasNext()) {

                Authorizable authorizable = members.next();

                boolean skipOmitted = false;
                for (String omittedGroup : CAFUtils.groupsAlwaysOmittedFromRecursion()) {
                    if (omittedGroup.equalsIgnoreCase(authorizable.getID())) {
                        skipOmitted = true;
                        break;
                    }
                }

                if (!skipOmitted) {

                    groupMembers.add(authorizable.getID());

                }
            }

            return groupMembers;
        }

        public static boolean recursiveIsMember(Group group, Authorizable currentUserOrGroup) throws RepositoryException {
            if (group == null) {
                throw new IllegalArgumentException("Group cannot be null.");
            }
            if (currentUserOrGroup == null) {
                throw new IllegalArgumentException("currentUserOrGroup cannot be null.");
            }
            if (!(group instanceof Group)) {
                throw new IllegalArgumentException("Provided group is not a valid Group instance.");
            }

            boolean isMember = false;
            try {
                isMember = group.isMember(currentUserOrGroup);
            } catch (NullPointerException e) {
                isMember = alternativeRecursiveIsMember(group, currentUserOrGroup.getID());
                logger.warn("null pointer exception when attempting OOTB .isMember group check for group {} for user {}", group.getID(), currentUserOrGroup.getID());
            }

            return isMember;
        }

        public static boolean alternativeRecursiveIsMember(Group group, String userId) throws RepositoryException {
            boolean isMember = false;

            if (null != group) {

                HashSet<Group> groupsToCheck = new HashSet<>();

                // check users first
                for (Iterator<Authorizable> it = group.getMembers(); it.hasNext(); ) {
                    Authorizable userOrGroup = it.next();
                    if (null != userOrGroup) {
                        if (!userOrGroup.isGroup()) {
                            isMember = userOrGroup.getID().equals(userId);

                            if (isMember) {
                                return true;
                            }
                        } else {
                            groupsToCheck.add((Group) userOrGroup);
                        }
                    }
                }

                // check groups
                for (Group groupToCheck : groupsToCheck) {
                    if (null != groupToCheck) {
                        isMember = alternativeRecursiveIsMember(groupToCheck, userId);

                        if (isMember) {
                            return true;
                        }
                    }
                }
            }

            return isMember;
        }

        private static boolean canUserDownloadAsset(String path, User currentUser, Session serviceUserSession, UserManager serviceUserManager,
                                                    Map<String, Boolean> denyCache, Map<String, Boolean> allowCache) throws RepositoryException {

            String metadataPath = path + CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA;
            if (!serviceUserSession.nodeExists(metadataPath)) {
                return false; // No metadata node, default to allowed
            }

            Node assetMetadataNode = serviceUserSession.getNode(metadataPath);
            if (assetMetadataNode == null) {
                return false; // No node found, default to allowed
            }

            boolean downloadAllowed = true;

            // Check "download not allowed" on the asset
            if (assetMetadataNode.hasProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_NOTALLOWED)) {
                Property denyDownloadProperty = assetMetadataNode.getProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_NOTALLOWED);
                downloadAllowed = checkSingleAssetOrFolderProperties(true, denyDownloadProperty, serviceUserManager, currentUser);
            }

            // If still allowed, check parent folders for denial
            if (downloadAllowed) {
                Node parentFolderNode = assetMetadataNode.getParent().getParent();
                boolean denied = recursivelyCheckParentFoldersForDeniedDownloadAccess(
                        parentFolderNode, currentUser, serviceUserSession, serviceUserManager, denyCache
                );
                if (denied) {
                    downloadAllowed = false;
                }
            }

            // If not allowed, check explicit allows
            if (!downloadAllowed) {
                // Check explicit allow on the asset
                if (assetMetadataNode.hasProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_ALLOWED)) {
                    Property downloadAllowedProperty = assetMetadataNode.getProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_ALLOWED);
                    downloadAllowed = checkSingleAssetOrFolderProperties(false, downloadAllowedProperty, serviceUserManager, currentUser);
                }

                // If still not allowed, check parent folders for explicit allows
                if (!downloadAllowed) {
                    Node parentFolderNode = assetMetadataNode.getParent().getParent();
                    downloadAllowed = recursivelyCheckParentFoldersForExplicitlyAllowedDownloadAccess(
                            parentFolderNode, currentUser, serviceUserSession, serviceUserManager, allowCache
                    );
                }
            }

            return downloadAllowed;
        }

        private static boolean recursivelyCheckParentFoldersForDeniedDownloadAccess(Node folderNode, User currentUser, Session serviceUserSession,
                                                                                    UserManager serviceUserManager, Map<String, Boolean> denyCache) throws RepositoryException {
            if (folderNode == null || folderNode.getPath().equals(CAFConstants.CAF_DAM_ROOT)) {
                return false;
            }

            String folderPath = folderNode.getPath();
            if (denyCache.containsKey(folderPath)) {
                return denyCache.get(folderPath);
            }

            boolean denied = false;
            if (isFolderNode(folderNode)) {
                if (folderNode.hasNode(CAFConstants.JCR_CONTENT_METADATA)) {
                    Node metadataNode = folderNode.getNode(CAFConstants.JCR_CONTENT_METADATA);
                    if (metadataNode.hasProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_NOTALLOWED)) {
                        Property denyDownloadProperty = metadataNode.getProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_NOTALLOWED);
                        denied = !checkSingleAssetOrFolderProperties(true, denyDownloadProperty, serviceUserManager, currentUser);
                    }
                }
            }

            // If not denied yet, move up the tree
            if (!denied) {
                denied = recursivelyCheckParentFoldersForDeniedDownloadAccess(folderNode.getParent(), currentUser, serviceUserSession, serviceUserManager, denyCache);
            }

            denyCache.put(folderPath, denied);
            return denied;
        }

        private static boolean recursivelyCheckParentFoldersForExplicitlyAllowedDownloadAccess(Node folderNode, User currentUser, Session serviceUserSession,
                                                                                               UserManager serviceUserManager, Map<String, Boolean> allowCache) throws RepositoryException {
            if (folderNode == null || folderNode.getPath().equals(CAFConstants.CAF_DAM_ROOT)) {
                return false;
            }

            String folderPath = folderNode.getPath();
            if (allowCache.containsKey(folderPath)) {
                return allowCache.get(folderPath);
            }

            boolean accessAllowed = false;
            if (isFolderNode(folderNode)) {
                if (folderNode.hasNode(CAFConstants.JCR_CONTENT_METADATA)) {
                    Node metadataNode = folderNode.getNode(CAFConstants.JCR_CONTENT_METADATA);
                    if (metadataNode.hasProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_ALLOWED)) {
                        Property allowDownloadProperty = metadataNode.getProperty(CAFConstants.CAF_PROPERTY_RIGHTS_DOWNLOAD_ALLOWED);
                        accessAllowed = checkSingleAssetOrFolderProperties(false, allowDownloadProperty, serviceUserManager, currentUser);
                    }
                }
            }

            // If still not allowed, move up
            if (!accessAllowed) {
                accessAllowed = recursivelyCheckParentFoldersForExplicitlyAllowedDownloadAccess(folderNode.getParent(), currentUser, serviceUserSession, serviceUserManager, allowCache);
            }

            allowCache.put(folderPath, accessAllowed);
            return accessAllowed;
        }

        private static boolean isFolderNode(Node node) throws RepositoryException {
            return node.isNodeType(JcrResourceConstants.NT_SLING_ORDERED_FOLDER) ||
                    node.isNodeType(JcrResourceConstants.NT_SLING_FOLDER);
        }

        private static boolean checkSingleAssetOrFolderProperties(boolean isForBrowseOnly, Property property, UserManager serviceUserManager, User currentUser) throws RepositoryException {
            boolean downloadAllowed = isForBrowseOnly;

            HashSet<String> userOrGroupStringsHashSet = new HashSet<>();
            if (property.isMultiple()) {
                for (Value value : property.getValues()) {
                    userOrGroupStringsHashSet.add(value.getString());
                }
            } else {
                String[] userOrGroupsStringsArray = property.getString().split(CAFConstants.COMMA);
                userOrGroupStringsHashSet.addAll(Arrays.asList(userOrGroupsStringsArray));
            }

            for (String userOrGroupString : userOrGroupStringsHashSet) {
                Authorizable userOrGroup = serviceUserManager.getAuthorizable(userOrGroupString);
                if (null != userOrGroup) {
                    if (!userOrGroup.isGroup()) {
                        if (userOrGroup.getID().equals(currentUser.getID())) {
                            downloadAllowed = !isForBrowseOnly;
                            break;
                        }
                    } else {
                        Group group = (Group) userOrGroup;
                        if (recursiveIsMember(group, currentUser)) {
                            downloadAllowed = !isForBrowseOnly;
                            break;
                        }
                    }
                }
            }

            return downloadAllowed;
        }

        /**
         * get (or create if not found) a new group based on the company ID. Display Name has A_C_companyname_companycode, ID is "automated_company_companyId"
         * add the company group to the A_RSG group
         */
        public static boolean processIndividualCompanyCUG(RSGCompany company, Group companyCUG,
                                                          boolean doReplication, Replicator replicator, ReplicationOptions replicationOptions,
                                                          ResourceResolver serviceResourceResolver) throws RepositoryException, ReplicationException {
            boolean isNew = false;
            boolean displayNameUpdateNeeded = false;
            boolean statusUpdateNeeded = false;
            boolean activationNeeded = false;
            boolean contractsUpdateNeeded = false;

            String companyPath = GetCompanyContractsFolderPath(Integer.parseInt(company.getCompanyCode()));
            String companyContractsPath = companyPath + CAFConstants.BACKSLASH + CAFConstants.CONTRACTS;
            String existingContractsPath = StringUtils.EMPTY;

            Gson gson = new GsonBuilder()
                    .disableHtmlEscaping()
                    .setPrettyPrinting()
                    .registerTypeAdapter(LocalDate.class,
                            (JsonSerializer<LocalDate>) (date, type, ctx) -> new JsonPrimitive(date.toString()))
                    .registerTypeAdapter(LocalDate.class,
                            (JsonDeserializer<LocalDate>) (json, type, ctx) -> LocalDate.parse(json.getAsString()))
                    .create();

            Session session = serviceResourceResolver.adaptTo(Session.class);
            assert session != null;

            // set group's display title
            String companyCUGTitle = CAFConstants.COMPANY_CUG_TITLE_PREFIX
                    + CAFUtils.cleanString(company.getCompanyName()).toUpperCase()
                    + CAFConstants.UNDERSCORE + company.getCompanyCode();

            String existingCafGroupStatus = StringUtils.EMPTY;

            if (null == companyCUG) {
                UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);

                // create the group
                // break folders up for max 1k per folder

                String intermediatePath = CAFUtils.getNumericIntermediatePath(CAFConstants.COMPANY_CUG_INTERMEDIATE_PATH, Integer.parseInt(company.getCompanyCode()));
                PrincipalImpl p = new PrincipalImpl(company.getCompanyCUGName());
                assert userManager != null;
                companyCUG = userManager.createGroup(company.getCompanyCUGName(), p, intermediatePath);

                isNew = true;
                contractsUpdateNeeded = true;

                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "company CUG created: {}", companyCUGTitle);
            } else {
                // check if a company group name update is needed
                Value[] companyDisplayNameValue = companyCUG.getProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME);
                String existingTitle;
                if (null != companyDisplayNameValue && null != companyDisplayNameValue[0]) {
                    existingTitle = companyDisplayNameValue[0].getString();
                    if (!existingTitle.equals(companyCUGTitle)) {
                        logger.info("company group {} display name changing from {} to {}", companyCUG.getID(), existingTitle, companyCUGTitle);
                        displayNameUpdateNeeded = true;
                    }
                } else {
                    displayNameUpdateNeeded = true;
                }

                // check if company is set as INACTIVE and needs updating to ACTIVE
                Value[] existingCafGroupStatusValue = companyCUG.getProperty(CAFConstants.DOTSLASH
                        + CAFConstants.PROFILE
                        + CAFConstants.BACKSLASH
                        + CAFConstants.CAF_CUG_STATUS_PROPERTY);
                if (null != existingCafGroupStatusValue && null != existingCafGroupStatusValue[0]) {
                    existingCafGroupStatus = existingCafGroupStatusValue[0].getString();
                }
                if (!existingCafGroupStatus.equalsIgnoreCase(CAFConstants.STATE_ACTIVE)) {
                    statusUpdateNeeded = true;
                }

                // check if activation is needed
                if (!displayNameUpdateNeeded && !statusUpdateNeeded) {
                    String companyGroupPath = companyCUG.getPath();
                    Resource companyGroupResource = serviceResourceResolver.getResource(companyGroupPath);
                    String lastReplicationStatus = companyGroupResource.getValueMap().get(ReplicationStatus.NODE_PROPERTY_LAST_REPLICATION_ACTION, String.class);
                    if (null == lastReplicationStatus || !lastReplicationStatus.equalsIgnoreCase(CAFConstants.STATE_ACTIVATE)) {
                        activationNeeded = true;
                        logger.info("in-term company group is not published. Publishing group {} with path {}.", companyCUGTitle, companyGroupPath);
                    }
                }

                // check if contract update is needed
                existingContractsPath = GetCompanyContractProfilePath(companyCUG);
                if (StringUtils.isEmpty(existingContractsPath)) {
                    contractsUpdateNeeded = true;
                } else if (!existingContractsPath.equals(companyContractsPath)) {
                    contractsUpdateNeeded = true;
                } else {
                    Node companyNode = JcrUtils.getNodeIfExists(companyPath, session);
                    if (null == companyNode) {
                        contractsUpdateNeeded = true;
                    } else {
                        Node contractsNode = JcrUtils.getNodeIfExists(companyContractsPath, session);
                        if (null == contractsNode) {
                            contractsUpdateNeeded = true;
                        } else {
                            if (!contractsNode.hasProperty("data")) {
                                contractsUpdateNeeded = true;
                            } else {
                                Value[] existingDataValues = contractsNode.getProperty("data").getValues();

                                List<String> existingDataList = Arrays.stream(existingDataValues)
                                        .map(v -> {
                                            try {
                                                return v.getString();
                                            } catch (RepositoryException e) {
                                                logger.error("Error reading contract data value for company {}: {}", company.getCompanyCode(), e.getMessage(), e);
                                                return "";
                                            }
                                        })
                                        .collect(Collectors.toList());

                                // Serialize current contracts list into JSON strings
                                List<String> newContractsJson = company.getContracts().stream()
                                        .map(gson::toJson)
                                        .collect(Collectors.toList());

                                // Compare
                                if (existingDataList.size() != newContractsJson.size() ||
                                        !existingDataList.equals(newContractsJson)) {
                                    contractsUpdateNeeded = true;
                                    logger.debug("Contract data differs for company {} — update required.", company.getCompanyCode());
                                }
                            }
                        }
                    }
                }
            }

            if (isNew || contractsUpdateNeeded || displayNameUpdateNeeded || statusUpdateNeeded || activationNeeded) {
                ValueFactory valueFactory = session.getValueFactory();

                if (isNew || displayNameUpdateNeeded) {
                    Value companyNameValue = valueFactory.createValue(companyCUGTitle, PropertyType.STRING);
                    companyCUG.setProperty(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME, companyNameValue);
                }

                if (statusUpdateNeeded) {
                    Value cafGroupStatusValue = valueFactory.createValue(CAFConstants.STATE_ACTIVE, PropertyType.STRING);
                    companyCUG.setProperty(CAFConstants.DOTSLASH
                            + CAFConstants.PROFILE
                            + CAFConstants.BACKSLASH
                            + CAFConstants.CAF_CUG_STATUS_PROPERTY, cafGroupStatusValue);

                    logger.info("{} property for group {} with display name {} being changed from {} to {}", CAFConstants.CAF_CUG_STATUS_PROPERTY, companyCUG.getID(), companyCUGTitle, existingCafGroupStatus, CAFConstants.STATE_ACTIVE);
                }

                if (contractsUpdateNeeded) {
                    JcrUtils.getOrCreateByPath(
                            companyPath, "sling:OrderedFolder", session
                    );
                    Node contractsNode = JcrUtils.getOrCreateByPath(
                            companyContractsPath, "nt:unstructured", session
                    );

                    // Convert each contract to JSON and save as multi-valued String property
                    String[] contractsArray = company.getContracts().stream()
                            .map(gson::toJson)
                            .toArray(String[]::new);
                    contractsNode.setProperty("data", contractsArray);
                    contractsNode.setProperty("jcr:lastModified", Calendar.getInstance());
                    contractsNode.setProperty("companyCode", company.getCompanyCode());
                    contractsNode.setProperty("companyName", company.getCompanyName());
                    contractsNode.setProperty("companyCUGName", company.getCompanyCUGName());

                    logger.info("Contract data updated for company {}", company.getCompanyCode());

                    // Update group profile pointer if missing or outdated
                    if (StringUtils.isEmpty(existingContractsPath)) {
                        existingContractsPath = GetCompanyContractProfilePath(companyCUG);
                    }

                    if (!existingContractsPath.equals(companyContractsPath)) {
                        companyCUG.setProperty(CAFConstants.PROFILE_RSG_CONTRACTS_PATH, valueFactory.createValue(companyContractsPath));
                        logger.info("Set contracts pointer for company {} -> {}", company.getCompanyCode(), companyContractsPath);
                    }
                }

                session.refresh(true);
                session.save();

                if (doReplication) {
                    replicator.replicate(session, ReplicationActionType.ACTIVATE, companyCUG.getPath(), replicationOptions);
                }
            }

            return isNew;
        }

        public static String GetCompanyContractsFolderPath(int companyCode) {
            String folderPath = StringUtils.EMPTY;

            try {
                int parentFolderCode = companyCode / 1000;
                int firstChildCode = (companyCode / 100) % 10;
                folderPath = CAFConstants.RSG_COMPANIES_DATA_PATH
                        + CAFConstants.BACKSLASH
                        + parentFolderCode
                        + CAFConstants.BACKSLASH
                        + firstChildCode
                        + CAFConstants.BACKSLASH
                        + companyCode;
            }
            catch (NumberFormatException e) {
                logger.error(e.getMessage(), e);
            }
            return folderPath;
        }

        public static List<RSGCategory> GetParentCategories(String categoryId, ResourceResolver serviceResourceResolver, Logger logger) {
            List<RSGCategory> parents = new ArrayList<>();
            if (StringUtils.isBlank(categoryId)) return parents;

            try {
                String basePath = "/content/caf-data/rsg/categories";
                Session session = serviceResourceResolver.adaptTo(Session.class);
                if (session == null) return parents;

                // Resolve this category
                String folderName = categoryId.substring(0, 2);
                String categoryPath = basePath + "/" + folderName + "/" + categoryId;
                Node categoryNode = JcrUtils.getNodeIfExists(categoryPath, session);

                // Traverse upwards until no parent
                while (categoryNode != null && categoryNode.hasProperty("categoryParentId")) {
                    String parentId = categoryNode.getProperty("categoryParentId").getString();
                    if (StringUtils.isBlank(parentId)) break;

                    String parentFolder = parentId.substring(0, 2);
                    String parentPath = basePath + "/" + parentFolder + "/" + parentId;
                    Node parentNode = JcrUtils.getNodeIfExists(parentPath, session);

                    if (parentNode == null) break;

                    RSGCategory parent = new RSGCategory();
                    parent.setCategoryId(parentNode.getProperty("categoryId").getString());
                    parent.setCategoryName(parentNode.getProperty("categoryName").getString());
                    parent.setCategoryParentId(parentNode.getProperty("categoryParentId").getString());
                    parent.setCategoryLevel(parentNode.getProperty("categoryLevel").getString());

                    parents.add(parent);
                    categoryNode = parentNode;
                }

            } catch (RepositoryException e) {
                logger.error("Error retrieving parents for category {}: {}", categoryId, e.getMessage(), e);
            }

            return parents;
        }

        public static boolean IsRSGContractValid(RSGContract contract) {
            return contract.getCurrentStatus().equalsIgnoreCase(CAFConstants.RSG_FULLY_EXECUTED_STATUS_CODE)
                    && (contract.getTermEndDt().isEqual(LocalDate.now()) || contract.getTermEndDt().isAfter(LocalDate.now())
                    && (contract.getTermStartDt().isEqual(LocalDate.now()) || contract.getTermStartDt().isBefore(LocalDate.now())));
        }

        public static String GetCompanyContractProfilePath(Group companyCUG) throws RepositoryException {
            Value[] existingPathValues = companyCUG.getProperty(CAFConstants.PROFILE_RSG_CONTRACTS_PATH);
            return (existingPathValues != null && existingPathValues.length > 0)
                    ? existingPathValues[0].getString()
                    : StringUtils.EMPTY;
        }

        public static boolean AddManualGroupExpirationNodesForUser(boolean changesMade, String userPath, String groupId, Calendar dateAdded, ResourceResolver resolver) throws RepositoryException, PersistenceException {
            return AddManualGroupExpirationNodesForUser(changesMade, userPath, groupId, dateAdded, -1, resolver);
        }

        public static boolean AddManualGroupExpirationNodesForUser(boolean changesMade, String userPath, String groupId, Calendar dateAdded, int itemIndex, ResourceResolver resolver) throws RepositoryException, PersistenceException {

            Resource userProfileResource = resolver.getResource(userPath + CAFConstants.BACKSLASH + CAFConstants.PROFILE);

            if (userProfileResource != null) {
                Resource overridesResource = userProfileResource.getChild(CAFConstants.NODENAME_GROUPS_EXPIRATION);
                Node overridesNode = null;

                if (overridesResource == null) {
                    Session session = resolver.adaptTo(Session.class);
                    if (null != session) {
                        overridesNode = session
                                .getNode(userPath + CAFConstants.BACKSLASH + CAFConstants.PROFILE)
                                .addNode(CAFConstants.NODENAME_GROUPS_EXPIRATION, org.apache.jackrabbit.JcrConstants.NT_UNSTRUCTURED);
                        changesMade = true;
                    }
                } else {
                    overridesNode = overridesResource.adaptTo(Node.class);
                }

                if (null != overridesNode) {
                    // count the item nodes, if not passed in
                    if (itemIndex == -1) {
                        itemIndex = overridesNode.hasNodes() ? (int) overridesNode.getNodes().getSize() : 0;
                    }

                    Node newNode = overridesNode.addNode("item" + itemIndex, org.apache.jackrabbit.JcrConstants.NT_UNSTRUCTURED);
                    newNode.setProperty(CAFConstants.CAF_PROPERTY_GROUPID, groupId);
                    newNode.setProperty(CAFConstants.CAF_PROPERTY_DATEADDED, dateAdded);
                    resolver.commit();
                    changesMade = true;
                }
            }

            return changesMade;
        }
    }

    public static class CookieUtils {

        private static String compressString(String str) {

            try {
                byte[] data = str.getBytes(StandardCharsets.UTF_8);

                // Create a ByteArrayOutputStream to hold the compressed data
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

                // Create a GZIPOutputStream to compress the data
                try (GZIPOutputStream gzipOutputStream = new GZIPOutputStream(byteArrayOutputStream)) {
                    gzipOutputStream.write(data);  // Compress the data
                }

                // Get the compressed byte array
                byte[] compressedData = byteArrayOutputStream.toByteArray();

                return Base64.getEncoder().encodeToString(compressedData);
            } catch (IOException e) {
                logger.error("cannot compress string {}", str, e);
            }

            return str;
        }

        private static String decompressString(String compressedString) {
            try {
                // Decode the Base64 string into the compressed byte array
                byte[] compressedData = Base64.getDecoder().decode(compressedString);

                // Create a GZIPInputStream to decompress the data
                try (GZIPInputStream gzipInputStream = new GZIPInputStream(new ByteArrayInputStream(compressedData));
                     ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
                    // Read the decompressed data
                    byte[] buffer = new byte[1024];
                    int len;
                    while ((len = gzipInputStream.read(buffer)) != -1) {
                        byteArrayOutputStream.write(buffer, 0, len);
                    }

                    // Convert the decompressed data to a string
                    return byteArrayOutputStream.toString("UTF-8");
                } catch (IOException e) {
                    logger.error("cannot decompress string {}", compressedString, e);
                }
            } catch (IllegalArgumentException e) {
                logger.error("cannot decompress string {}", compressedString, e);
            }

            return null;
        }

        public static void CreateCookie(String cookieName, String cookieValue, HttpServletResponse httpServletResponse) {
            Cookie cookie = new Cookie(cookieName, cookieValue);
            cookie.setPath(CAFConstants.BACKSLASH);
            CookieUtil.addCookie(cookie, httpServletResponse);
        }

        public static void CreateEncryptedCookie(String cookieName, String cookieValue, HttpServletResponse httpServletResponse, CryptoSupport cryptoSupport) throws CryptoException {
            cookieValue = cryptoSupport.protect(compressString(cookieValue));
            CreateCookie(cookieName, cookieValue, httpServletResponse);
        }

        public static Cookie GetCookie(String cookieName, HttpServletRequest httpServletRequest) {
            Cookie[] cookies = httpServletRequest.getCookies();
            if (null != cookies) {
                for (Cookie cookie : cookies) {
                    if (cookie.getName().equalsIgnoreCase(cookieName)) {
                        return cookie;
                    }
                }
            }
            return null;
        }

        public static String GetDecryptedCookieValue(String cookieName, HttpServletRequest httpServletRequest, CryptoSupport cryptoSupport) throws CryptoException {
            Cookie cookie = GetCookie(cookieName, httpServletRequest);

            if (null != cookie) {
                return decompressString(cryptoSupport.unprotect(cookie.getValue()));
            }
            return null;
        }

        public static void DeleteCookie(String cookieName, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
            Cookie cookie = GetCookie(cookieName, httpServletRequest);
            if (null != cookie) {
                cookie.setPath(CAFConstants.BACKSLASH);
                cookie.setMaxAge(0);
                CookieUtil.addCookie(cookie, httpServletResponse);
            }
        }
    }

    public static class WordUtils {
        private final static Set<Character> TITLE_CASE_DELIMITERS = new HashSet<>();

        static {
            TITLE_CASE_DELIMITERS.add(' ');
            TITLE_CASE_DELIMITERS.add('.');
            TITLE_CASE_DELIMITERS.add(',');
            TITLE_CASE_DELIMITERS.add(';');
            TITLE_CASE_DELIMITERS.add('/');
            TITLE_CASE_DELIMITERS.add('-');
            TITLE_CASE_DELIMITERS.add('(');
            TITLE_CASE_DELIMITERS.add(')');
        }

        private final static Set<String> TITLE_UPPERCASED_WORDS = new HashSet<>();

        static {
            TITLE_UPPERCASED_WORDS.add("2D");
            TITLE_UPPERCASED_WORDS.add("3D");
            TITLE_UPPERCASED_WORDS.add("CNBC");
            TITLE_UPPERCASED_WORDS.add("IO");
            TITLE_UPPERCASED_WORDS.add("NBC");
        }

        private final static Set<String> TITLE_SMALLCASED_WORDS = new HashSet<>();

        static {
            TITLE_SMALLCASED_WORDS.add("a");
            TITLE_SMALLCASED_WORDS.add("an");
            //TITLE_SMALLCASED_WORDS.add("the");
            TITLE_SMALLCASED_WORDS.add("for");
            TITLE_SMALLCASED_WORDS.add("in");
            TITLE_SMALLCASED_WORDS.add("on");
            TITLE_SMALLCASED_WORDS.add("of");
            TITLE_SMALLCASED_WORDS.add("and");
            TITLE_SMALLCASED_WORDS.add("but");
            TITLE_SMALLCASED_WORDS.add("or");
            TITLE_SMALLCASED_WORDS.add("nor");
            TITLE_SMALLCASED_WORDS.add("to");
        }

        public static String toCapitalizedWord(String oneWord) {
            if (oneWord.length() < 1) {
                return oneWord.toUpperCase();
            } else if (TITLE_UPPERCASED_WORDS.contains(oneWord.toUpperCase())) {
                return oneWord.toUpperCase();
            }
            return "" + Character.toTitleCase(oneWord.charAt(0)) + oneWord.substring(1).toLowerCase();
        }

        public static String toTitledWord(String oneWord) {
            if (TITLE_SMALLCASED_WORDS.contains(oneWord.toLowerCase())) {
                return oneWord.toLowerCase();
            } else if (TITLE_UPPERCASED_WORDS.contains(oneWord.toUpperCase())) {
                return oneWord.toUpperCase();
            }
            return toCapitalizedWord(oneWord);
        }

        public static String toTitleCase(String str) {
            StringBuilder result = new StringBuilder();
            StringBuilder oneWord = new StringBuilder();

            char previousDelimiter = 'x';
            /* on start, always move to upper case */
            for (char c : str.toCharArray()) {
                if (TITLE_CASE_DELIMITERS.contains(c)) {
                    if (previousDelimiter == '-' || previousDelimiter == 'x') {
                        result.append(toCapitalizedWord(oneWord.toString()));
                    } else {
                        result.append(toTitledWord(oneWord.toString()));
                    }
                    oneWord.setLength(0);
                    result.append(c);
                    previousDelimiter = c;
                } else {
                    oneWord.append(c);
                }
            }
            if (previousDelimiter == '-' || previousDelimiter == 'x') {
                result.append(toCapitalizedWord(oneWord.toString()));
            } else {
                result.append(toTitledWord(oneWord.toString()));
            }
            return result.toString();
        }
    }

    public static class EncryptionUtil {

        public static String hashWithSHA256(String input, EncryptionConfig encryptionConfig) {
            if (StringUtils.isNotEmpty(input)) {
                try {

                    input = input.toLowerCase();

                    String salt = encryptionConfig.getEncryption_salt();
                    if (StringUtils.isNotEmpty(salt)) {
                        input = salt + input;
                    }

                    // Get a MessageDigest instance for SHA-256
                    MessageDigest digest = MessageDigest.getInstance("SHA-256");

                    // Convert the input string to bytes and calculate the hash
                    byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));

                    // Convert the byte array to a hexadecimal string
                    StringBuilder hexString = new StringBuilder();
                    for (byte b : hashBytes) {
                        String hex = Integer.toHexString(0xff & b); // Convert to unsigned hex
                        if (hex.length() == 1) {
                            hexString.append('0'); // Ensure two characters for each byte
                        }
                        hexString.append(hex);
                    }
                    return hexString.toString();
                } catch (NoSuchAlgorithmException e) {
                    logger.error("Error while hashing string with SHA-256", e);
                }
            }

            return null;
        }
    }

    public static String htmlToPlain(String html) {
        if (html == null) return "";

        // Preserve breaks for common block/line tags
        String s = html
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p\\s*>", "\n\n")
                .replaceAll("(?i)</h[1-6]\\s*>", "\n\n")
                .replaceAll("(?i)</div\\s*>", "\n\n")
                .replaceAll("(?i)</li\\s*>", "\n")
                .replaceAll("(?i)<li\\s*>", "• ");

        // Drop script/style and all remaining tags
        s = s.replaceAll("(?is)<script.*?>.*?</script>", "")
                .replaceAll("(?is)<style.*?>.*?</style>", "")
                .replaceAll("(?s)<[^>]+>", "");

        // Optional: unescape HTML entities if commons-text is available in your runtime
        try {
            s = org.apache.commons.text.StringEscapeUtils.unescapeHtml4(s);
        } catch (Throwable ignore) { /* skip if not present */ }

        return s.replace('\u00A0', ' ')
                .replaceAll("[ \\t\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    public static void sendJsonAsFileToAzureFunction(Map<String, Object> exportJson, String filename, String uri, AzureFunctionsConfig azureFunctionsConfig) {

        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            final String azureUploadURI = azureFunctionsConfig.getAzure_base_url() + uri;
            final String azureCode = azureFunctionsConfig.getAzure_key();
            final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

            HttpPost httpPost = new HttpPost(azureUploadURI);
            httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
            httpPost.setHeader(azureKeyHeader, azureCode);

            ObjectMapper mapper = new ObjectMapper();
            String jsonPayload = mapper.writeValueAsString(exportJson);

            // --- Compress to GZIP ---
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzipOut = new GZIPOutputStream(baos)) {
                gzipOut.write(jsonPayload.getBytes(StandardCharsets.UTF_8));
            }
            byte[] gzippedBytes = baos.toByteArray();

            // Stream gzipped JSON as file
            InputStreamBody fileBody = new InputStreamBody(
                    new ByteArrayInputStream(gzippedBytes),
                    ContentType.DEFAULT_BINARY,   // generic binary type
                    filename
            );

            HttpEntity multipart = MultipartEntityBuilder.create()
                    .addPart("file", fileBody)
                    .build();

            httpPost.setEntity(multipart);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                int statusCode = response.getStatusLine().getStatusCode();
                if (statusCode == 200 || statusCode == 202) {
                    logger.error("JSON file streamed successfully to Azure Function");
                } else {
                    logger.error("Upload failed, status: {}", statusCode);
                }
            }
        } catch (java.io.IOException e) {
            logger.error("error in get user and groups job", e);
        }
    }

    public static class LocalDateAdapter extends TypeAdapter<LocalDate> {
        @Override
        public void write(JsonWriter jsonWriter, LocalDate localDate) throws IOException {
            jsonWriter.value(localDate != null ? localDate.toString() : null);
        }

        @Override
        public LocalDate read(JsonReader reader) throws IOException {
            String date = reader.nextString();
            return (date == null || date.isEmpty()) ? null : LocalDate.parse(date);
        }
    }
}
