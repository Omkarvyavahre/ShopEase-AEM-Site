package com.nbc.ubd.caf.core.constants;

import com.day.cq.dam.api.DamEvent;
import com.day.cq.wcm.api.NameConstants;
import org.osgi.annotation.versioning.ProviderType;

@ProviderType
public interface CAFConstants {
    String APPLICATION_JSON = "application/json";
    String AUTHORIZATION = "Authorization";
    String BASIC_WITH_SPACE = "Basic ";
    String COLON = ":";
    String PIPE_SPLITTER = "\\|";
    String TOPIC_FOLDER_METADATA_PROPAGATION = "com/caf/core/jobs/metadata/folders/propagation";
    String TOPIC_COPY_TAGS_TO_HOMEPAGES = "com/caf/core/jobs/copy-tags-to-homepages";
    String FOLDER_METADATA_PROPAGATION_ROOTPATH = "rootPath";
    String FOLDER_METADATA_PROPAGATION_LIST_OF_PROPERTIES_TO_FORCE = "rootPath";
    String JOB_PROPERTY_REQUEST_OBJECT = "requestObject";
    String AUTHORIZABLE_ID = "authorizableId";
    String TOPIC_UPDATE_TAGS_IN_AZURE = "com/caf/core/jobs/updateTagsInAzureTopic";
    String TOPIC_UPDATE_ASSETS_METADATA_IN_AZURE = "com/caf/core/jobs/updateAssetsMetadataInAzureTopic";
    String TOPIC_UPDATE_UG_IN_AZURE = "com/caf/core/jobs/updateUgInAzureTopic";
    String TOPIC_UPDATE_ASSETS_AS_FEATURED_FROM_TAGID = "com/caf/core/jobs/updateAssetAsFeaturedFromTagId";
    String JOB_PROPERTY_RUNMODE = "runMode";
    String JOB_PROPERTY_CHANGEPATH = "changePath";

    // RSG constants
    String RSG_SFTP_ORCHESTRATION_TOPIC = "com/caf/core/jobs/rsg/orchestration";
    String RSG_JOB_POSITIVE_TOPIC = "com/caf/core/jobs/rsg/positive-property";
    String RSG_JOB_NEGATIVE_TOPIC = "com/caf/core/jobs/rsg/negative-property";
    String RSG_JOB_INACTIVATE_COMPANY_TOPIC = "com/caf/core/jobs/rsg/inactivate-company";
    String RSG_AEM_FOLDER_ID_PROPERTY = "caf:rsg-property-ids";
    String RSG_AEM_GROUP_FOLDER_PATH_PROPERTY = "caf:rsg-property-path";
    String RSG_COMPANIES_DATA_PATH = "/content/caf-data/rsg/companies";
    String PROPERTY_CUG_INTERMEDIATE_PATH = "nbcu-rsg-property-groups";
    String PROPERTY_CUG_TITLE_PREFIX = "A_P";
    String PROPERTY_CUG_NAME_PREFIX = "automated_property_";
    String COMPANY_CUG_INTERMEDIATE_PATH = "nbcu-rsg-company-groups";
    String COMPANY_CUG_TITLE_PREFIX = "A_C_";
    String COMPANY_CUG_NAME_PREFIX = "automated_company_";
    String CAF_CUG_STATUS_PROPERTY = "caf:cugStatus";
    String REP_CUG_POLICY = "rep:cugPolicy";
    String CSV_FILENAME_LICENSEE_COMPANIES = "StnLicensee.csv";
    String CSV_FILENAME_LICENSEE_CONTACTS = "LicenseeContact.csv";
    String CSV_FILENAME_DLDICO = "Dldico.csv";
    String CSV_FILENAME_PRODUCT_GROUP_RIGHTS = "ProductGroupRights.csv";
    String CSV_FILENAME_PROPERTIES = "Property.csv";
    String CSV_FILENAME_TERRITORIES = "Territory.csv";
    String CSV_FILENAME_CATEGORIES = "STNCategory.csv";
    String CSV_FILENAME_CHANNELS = "SalesChannel.csv";
    String CSV_FILENAME_DEALMAKER = "DealMaker.csv";
    String RSG_FULLY_EXECUTED_STATUS_CODE = "FE";
    String RSG_PENDING_STATUS_CODE = "PE";
    String RSG_MESSAGE_READ_ACCESS_ALLOWED = "readAccessAllowed";
    String RSG_MESSAGE_PROPERTY_ID = "pgrPropertyId";
    String RSG_MESSAGE_PROPERTY_NAME = "pgrPropertyName";
    String RSG_MESSAGE_COMPANY_NAME = "pgrCompanyName";
    String RSG_MESSAGE_JSON_COMPANIES_LIST_NAME = "jsonCompaniesList";
    String NODE_PATH = "nodePath";
    String UPDATE_TYPE = "updateType";
    String PATHS = "paths";
    String RSG_MESSAGE_JOB_NUMBER = "rsMessageJobNumber";
    String RSG_MESSAGE_JOB_NUMBER_TOTAL = "rsMessageJobNumberTotal";
    String RSG_MESSAGE_PROPERTY_GROUP_AUTHORIZABLE_ID = "rsgPropertyGroupAuthorizableId";
    String RSG_MESSAGE_COMPANY_GROUP_AUTHORIZABLE_ID = "rsgCompanyGroupAuthorizableId";
    String QSTRING_CONTRACT_NUMBERS = "contractNumbers";
    String QSTRING_RSG_DO_COMPANY_CUG_ADDS = "doCompanyCUGAdds";
    String QSTRING_RSG_DO_POSITIVE_JOB = "doPositive";
    String QSTRING_RSG_DO_NEGATIVE_JOB = "doNegative";
    String QSTRING_RSG_DO_REPLICATE_GROUPS = "doReplicateGroups";
    String QSTRING_RSG_USER_OR_GROUP_ID = "user-or-group-id";
    String QSTRING_AEM_USER_ID = "aem-user-id";
    String QSTRING_ASSET_PATH = "asset-path";
    String MULTI_ASSET_PATHS = "asset-paths";
    String EVENT = "event";
    String QSTRING_RSG_DO_INACTIVATE_JOB = "doInactivate";
    String QSTRING_DO_JOBS = "doJobs";
    String QSTRING_FEATURE_FLAG = "featureFlag";
    String QSTRING_TID = "tid";
    String STATUS = "status";
    String MSG = "msg";
    String COMPANY_IDS = "companyIds";
    String COMMA_DELIMITED_COMPANY_GROUPS_TO_KEEP = "companyGroupsToKeep";
    String STRING_DELIMITER_LEVEL_1 = "!@#";

    // Collections constants
    String AZURE_URI_GET_COLLECTIONS = "/api/get-all-collections-for-user";
    String AZURE_URI_CREATE_COLLECTION = "/api/create-collection";
    String AZURE_URI_DELETE_COLLECTIONS = "/api/delete-collections";
    String AZURE_URI_ADD_ASSETS = "/api/add-assets-to-collections";
    String AZURE_URI_REMOVE_ASSETS = "/api/delete-assets-from-collections";
    String ADD_TO_USER_COLLECTIONS_ID = "add-to-usercollection";
    String REMOVE_FROM_USER_COLLECTIONS_ID = "remove-from-usercollection";
    String DELETE_USER_COLLECTION = "delete-usercollection";
    String COLLECTION_NAME = "collectionName";

    String ORIGINAL = "original";

    String AZURE_URI_GET_PREFERENCES = "/api/get-all-preferences-for-user";
    String AZURE_URI_UPSERT_PREFERENCES = "/api/upsert-preferences-for-user";
    String AZURE_URI_GET_DOWNLOADS_LIST = "/api/get-all-downloads";
    String AZURE_URI_GET_USER_DOWNLOADS_LIST = "/api/get-all-downloads-for-user";

    String AZURE_ID = "azureId";

    // service user service names
    String SUBSERVICE_READ = "caf-serviceuser-read";
    String SUBSERVICE_WRITE = "caf-serviceuser-write";
    String SUBSERVICE_WRITE_NO_TRIGGER = "caf-serviceuser-write-nt";
    String OAUTH_SERVICE_USER = "caf-serviceuser-oauth";

    String TOPIC_CUG_JOB = "com/caf/core/jobs/managecugs";
    String TOPIC_RENDITION_JOB = "com/caf/core/jobs/addrendition";
    String TOPIC_AZURE_UPDATE_FONTS = "com/caf/core/jobs/azureupdatefonts";
    String TOPIC_AZURE_UPDATE_FONTS_UPLOAD_STATUS = "com/caf/core/jobs/azureupdatefontsuploadstatus";
    String TOPIC_AZURE_REQUEST_RENDITIONS = "com/caf/core/jobs/azurerequestrenditions";
    String TOPIC_IMPORT_PLACEHOLDER_ASSET = "com/caf/core/jobs/import-placeholder-asset";
    String TOPIC_SAVE_GROUPS_TO_PROFILE_NODE = "com/caf/core/jobs/save-groups-to-profile-node";
    String TOPIC_SAVE_SEARCH_INFO_TO_PROFILE_NODE = "com/caf/core/jobs/save-search-info-to-profile-node";
    String TOPIC_USER_SYNC_SENDER = "com/caf/core/jobs/user-sync-sender";
    String TOPIC_USER_SYNC_UPDATE_AUTHOR = "com/caf/core/jobs/user-sync-update-author";
    String TOPIC_ENSURE_CAF_DEFAULT_GROUP = "com/caf/core/jobs/ensure-caf-default-group";
    String TOPIC_SEND_ANNOUNCEMENTS = "com/caf/core/jobs/send-announcements";
    String TOPIC_ADD_AUDIT_ENTRIES = "com/caf/core/jobs/add-audit-entries";
    String TOPIC_AUDIT_ENTRIES_PUBLISH_TO_AUTHOR = "com/caf/core/jobs/audit-entry-publish-to-author";
    String TOPIC_MANUAL_GROUPS_EXPIRATION = "com/caf/core/jobs/manual-groups-expiration";

    String MESSAGE_RENDITION_TYPES = "rendition-type";

    String ANNOUNCEMENTS_PATH = "/content/asset-share-commons/en/announcements";

    // oauth constants
    String OAUTH_AZURE_PROD_URL_PREFIX = "https://nbcuextcb2c.b2clogin.com/nbcuextcb2c.onmicrosoft.com/oauth2/v2.0";
    String OAUTH_AZURE_NONPROD_URL_PREFIX = "https://nbcuextcstgb2c.b2clogin.com/nbcuextcstgb2c.onmicrosoft.com/oauth2/v2.0";
    String OAUTH_SCOPE = "scope";
    String OAUTH_USERS_ADDED_VIA_REGISTRATION_WORKFLOW_INTERMEDIATEPATH = "nbcu-external-registered";
    String OAUTH_OAP_SERVLET_URL = "conf/caf/services/public/oap";
    String OAUTH_AUTHORIZATION_URL_TEMPLATE = "/authorize?client_id=%s&redirect_uri=%s&scope=%s&response_type=code&prompt=login&nonce=defaultNonce&p=";
    String OAUTH_FACTORY_PID_DOMAINCONFIGS = "com.nbc.ubd.caf.core.config.DomainConfig";
    String OAUTH_CLIENT_ID = "oauth.client.id";
    String OAUTH_P_VALUE = "oauth.p.value";
    String ID = "id";
    String JSECURITYCHECK = "j_security_check";
    String USER_REGISTRATION_AUTHOR_SERVLET_SUFFIX = "conf/caf/services/author-register-new-user";
    String USER_SYNC_AUTHOR_SERVLET_SUFFIX = "conf/caf/services/author-user-sync";
    String UTIL_SERVLET_SUFFIX = "conf/caf/services/utils";
    String QUESTION_MARK = "?";
    String EQUALS_TO = "=";
    String COMMA = ",";
    String AMPERSAND = "&";
    String STATE = "state";
    String PROVIDER = "provider";
    String CONFIG_ID = "configid";
    String OAUTH_QUERYSTRING = "oauth";
    String OAUTH_FORCE_LOGIN_SERVLET_PATH = "/conf/caf/services/redirect-oauth";
    String NBCUNI_DOMAIN = "nbcuni.com";
    String EMAIL = "email";
    String WORKFLOW_COMMENT_FIELD = "comment";
    String REG_INPUT_FIRSTNAME = "givenName";
    String REG_INPUT_LASTNAME = "familyName";
    String REG_INPUT_COMPANY = "companyName";
    String REG_INPUT_CONTRACT_NUMBER = "contractNumber";
    String REG_INPUT_JOB_TITLE = "jobRole";
    String REG_INPUT_COUNTRY = "country";
    String REG_INPUT_PHONE = "phoneNumber";
    String REG_INPUT_HOSTNAME = "hostname";
    String REG_INPUT_NOEMAIL = "doNotSendEmail";
    String REG_INPUT_SITE = "site";
    String USER_TYPE = "userType";
    String USER_NODE_PATH = "userNodePath";
    String USER_ID = "userId";
    String SEARCH_PATHS = "searchPaths";
    String RSG_IDS = "rsgIds";
    String CAF_DEFAULT_GROUP_ID = "CAF_DEFAULT";
    String CAF_DEFAULT_SSO_GROUP_ID = "CAF_SSO_DEFAULT";
    String PARKS_DEFAULT_GROUP_ID = "CAF_DEFAULT_PARKS";
    String PSM_DEFAULT_GROUP_ID = "CAF_DEFAULT_PSM";
    String PROFILE = "profile";
    String PROFILE_EMAIL = "profile/email";
    String PROFILE_FIRSTNAME = "profile/givenName";
    String PROFILE_LASTNAME = "profile/familyName";
    String PROFILE_COMPANYNAME = "profile/companyName";
    String PROFILE_JOBTITLE = "profile/jobTitle";
    String PROFILE_STREET = "profile/street";
    String PROFILE_CITY = "profile/city";
    String PROFILE_PROVINCE = "profile/province";
    String PROFILE_POSTALCODE = "profile/postalCode";
    String PROFILE_COUNTRY = "profile/country";
    String PROFILE_PHONENUMBER = "profile/phoneNumber";
    String PROFILE_SSO_UID = "profile/ssoUid";
    String PROFILE_AZURE_ID = "profile/azureId";
    String PROFILE_LAST_LOGGED_ON = "profile/caf:lastLoggedOn";
    String PROFILE_LAST_LOGGED_OFF = "profile/caf:lastLoggedOff";
    String PROFILE_GROUPS_LIST = "caf:groupsList";
    String PROFILE_LAST_ACTIVITY_TIME = "profile/caf:lastActivityTime";
    String PROFILE_RSG_CONTRACTS_PATH = "profile/caf:rsg-contracts-data-path";
    String CONTRACTS = "contracts";
    String NODENAME_GROUPS_EXPIRATION = "caf-groups-expiration-overrides";
    String PROFILE_GROUPS_EXPIRATION_NODE = "profile/" + NODENAME_GROUPS_EXPIRATION;
    String PROPERTY_TYPEHINT_SUFFIX = "@TypeHint";
    String AUDIT_SERVLET_URL_SUFFIX = "conf/caf/services/add-audit-entry";
    String AUDIT_MULTI_SERVLET_URL_SUFFIX = "conf/caf/services/add-audit-entries";
    String DATE = "Date";
    String SEARCH_PREDICATE_EXCLUDEPATHS_SUFFIX = "_excludepaths";
    String SAVED_SEARCH_LASTSAVEDQUERYDATE = "caf:searchLastSavedQueryDate";
    String SAVED_SEARCH_ALLOWED_PATHS = "caf:searchPaths";
    String SAVED_SEARCH_EXCLUDED_PATHS = "caf:excludedPaths";
    String SAVED_SEARCH_RSGIDS = "caf:searchRsgIds";
    String FONT_UPLOADED_AZF_PROP = "caf:fonts-uploaded-to-azure-functions";
    String FONT_UPLOADED_AZVM_PROP = "caf:fonts-uploaded-to-azure-vm";
    String CALENDAR_SIMPLE_DATE_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX";
    String PROPERTY_PATH_FOR_CUG_SETTING = "rep:cugPolicy/rep:principalNames";
    String PROPERTY_CUG_SETTING = "rep:principalNames";
    String ERROR_0001_REG_EMAIL_ADDRESS_EXISTS_ON_AUTHOR_MESSAGE = "Email address already exists (ErrorCode 0001).";
    String ERROR_0002_REG_EMAIL_ADDRESS_EXISTS_ON_PUBLISH_MESSAGE = "Email address already exists (ErrorCode 0002).";
    String REGEX_EMAIL = "^(?=.{1,64}@)[A-Za-z0-9_+-]+(\\.[A-Za-z0-9_-]+)*@[^-][A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*(\\.[A-Za-z]{2,})$";
    String REGEX_PHONE = "^[\\+]?[0-9]?[0-9]?[0-9]?\\s?[(|\\.]?[0-9]{3}[)]?[-\\s\\.]?[0-9]{3}[-\\s\\.]?[0-9]{4,6}$";
    String AUTHOR = "author";
    String PUBLISH = "publish";
    String PROD = "prod";
    String NON_PROD = "non-prod";
    String PROCESS_ARGS = "PROCESS_ARGS";
    String BACKSLASH = "/";
    String DOTSLASH = "./";
    String DOT = ".";
    String UNDERSCORE = "_";
    String SEARCH = "search";
    String FOLDER_SCHEMA = "folderMetadataSchema";
    String ASSETS_SCHEMA = "metadataSchema";
    String AZURE_FUNCTIONS_KEY_HEADER = "x-functions-key";
    String CAF_FOLDER_SCHEMA_PATH = "/conf/global/settings/dam/adminui-extension/foldermetadataschema/caf-schema-folders";
    String CAF_ASSETS_SCHEMA_PATH = "/conf/global/settings/dam/adminui-extension/metadataschema/caf-default";
    String PARKS_FOLDER_SCHEMA_PATH = "/conf/global/settings/dam/adminui-extension/foldermetadataschema/parks-schema-folders";
    String PARKS_ASSETS_SCHEMA_PATH = "/conf/global/settings/dam/adminui-extension/metadataschema/parks-default";
    String AUTHOR_USER_INTERMEDIATE_PATH = "nbcu-manual-withemail";
    String HOME_USERS_PATH = "/home/users";
    String HOME_GROUPS_PATH = "/home/groups";
    String LOG_PREFIX_STARTED = "STARTED: ";
    String LOG_PREFIX_COMPLETED = "COMPLETED: ";
    String LOG_PREFIX_FAILED = "FAILED: ";
    String LOG_PREFIX_PROGRESS = "PROGRESS: ";
    String LOG_PREFIX_ERROR = "ERROR: ";
    String PST_TIMEZONE = "America/Los_Angeles";
    String STATE_ARCHIVED = "archive";
    String STATE_SUSPENDED = "suspend";
    String STATE_ACTIVATE = "ACTIVATE";
    String STATE_ACTIVE = "active";
    String STATE_INACTIVE = "inactive";
    String STATE_DISABLED = "disabled";
    String STATE_STANDARD = "standard";
    String JCR_CONTENT_METADATA = "jcr:content/metadata";
    String CAF_PROPERTY_STUDIO = "caf:studio";
    String CAF_PROPERTY_IPFAMILY = "caf:ip-family";
    String CAF_PROPERTY_PROPERTY = "caf:property";
    String CAF_PROPERTY_CONTENTENGINE = "caf:contentengine";
    String CAF_PROPERTY_EVENTTYPE = "caf:eventtype";
    String CAF_PROPERTY_CHARACTER = "caf:character";
    String CAF_PROPERTY_TALENT = "caf:talent";
    String CAF_PROPERTY_PARTNER = "caf:partner";
    String CAF_PROPERTY_RESTRICTIONS = "caf:restrictions";
    String CAF_PROPERTY_ONSHELFYEAR = "caf:on-shelf-year";
    String CAF_PROPERTY_SEASONTYPE = "caf:season-type";
    String CAF_PROPERTY_YEAR = "caf:year";
    String CAF_PROPERTY_ADMIN_NOTES = "caf:admin-notes";
    String CAF_PROPERTY_RELATEDGUIDE = "caf:related-guide";
    String CAF_PROPERTY_RELATEDASSETS_SEARCHPHRASE = "caf:related-assets-search-phrase";
    String CAF_PROPERTY_EMBARGOEND_POD = "caf:embargo-end-pod";
    String CAF_PROPERTY_EMBARGOEND = "caf:embargo-end";
    String CAF_PROPERTY_DISCLAIMER = "caf:disclaimer";
    String CAF_PROPERTY_CATEGORY = "caf:category";
    String CAF_PROPERTY_EVENTS = "caf:events";
    String CAF_PROPERTY_PARK = "caf:park";
    String CAF_PROPERTY_HOTEL = "caf:hotel";
    String CAF_PROPERTY_RESORT = "caf:resort";
    String CAF_PROPERTY_KEYWORDS = "caf:keywords";
    String CAF_PROPERTY_HOMEPAGE_NO_IPFAMILY_ROLLUP = "caf:homepage-no-ipfamily-rollup";
    String CAF_PROPERTY_WATERMARK_PAGELEVEL = "caf:watermark-pagelevel";
    String CAF_PROPERTY_WATERMARK_PAGELEVEL_PAGENUMBERS = "caf:watermark-pagelevel-pagenumbers";
    String CAF_PROPERTY_WATERMARK_IMAGELEVEL = "caf:watermark-imagelevel";
    String CAF_PROPERTY_WATERMARK_IMAGELEVEL_FILETYPES = "caf:watermark-imagelevel-filetypes";
    String CAF_PROPERTY_WATERMARK_IMAGELEVEL_PAGENUMBERS = "caf:watermark-imagelevel-pagenumbers";
    String CAF_PROPERTY_WATERMARK_FORMATTING_TEXT = "caf:watermark-formatting-text";
    String CAF_PROPERTY_WATERMARK_FORMATTING_STYLE = "caf:watermark-formatting-style";
    String CAF_PROPERTY_WATERMARK_FORMATTING_WEIGHT = "caf:watermark-formatting-weight";
    String CAF_PROPERTY_WATERMARK_FORMATTING_FONT_STYLE = "caf:watermark-formatting-font-style";
    String CAF_PROPERTY_PROPAGATE_CAF_TAGS = "caf:propagate-caf-tags";
    String CAF_PROPERTY_PROPAGATE_WATERMARKING_PROFILE = "caf:propagate-watermarking-profile";
    String CAF_WATERMARK_REQUIRED = "watermarkRequired";
    String CAF_WATERMARK_NOT_REQUIRED = "watermarkNotRequired";
    String CAF_PROPERTY_ASSET_STATE = "caf:assetState";
    String CAF_PROPERTY_ASSET_TYPE = "caf:assettype";
    String CAF_PROPERTY_ASSET_TYPE_AUTOMATED = "caf:assettype-automated";
    String CAF_PROPERTY_ASSET_CATEGORY = "caf:assetcategory";
    String CAF_PROPERTY_REGIONS_COUNTRIES = "caf:regions-countries";
    String CAF_PROPERTY_REGIONS = "caf:regions";
    String CAF_PROPERTY_RIGHTS_DOWNLOAD_ALLOWED = "caf:rights-download-allowed";
    String CAF_PROPERTY_RIGHTS_DOWNLOAD_NOTALLOWED = "caf:rights-download-not-allowed";
    String CAF_PROPERTY_RIGHTS_WATERMARK_REQUIRED = "caf:rights-watermark-required";
    String CAF_PROPERTY_RIGHTS_WATERMARK_NOTREQUIRED = "caf:rights-watermark-notrequired";
    String CAF_PROPERTY_SHOW_ON_HOMEPAGE = "caf:show-on-homepage";
    String CAF_PROPERTY_FEATURED_ON_HOMEPAGE = "caf:featured-folder";
    String CAF_PROPERTY_FOLDER_BANNER_IMAGE = "caf:folder-banner-image";
    String CAF_PROPERTY_TAG_BANNER_IMAGE = "caf-tag-banner-image";
    String CAF_PROPERTY_TAG_THUMBNAIL_IMAGE = "caf-tag-thumbnail-image";
    String CAF_PROPERTY_TAG_FEATURED_ASSETS = "caf-tag-featuredassets";
    String CAF_PROPERTY_DATEADDED = "caf:date-added";
    String CAF_PROPERTY_GROUPID = "caf:group-id";
    String CAF_PROPERTY_FEATURED_FOR_TAGS = "caf:featured-for-tags";
    String CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS = "caf:override-expiration-days";
    String CAF_DAM_ROOT = "/content/dam/caf";
    String CAF_TAGS_ROOT = "/content/cq:tags/caf-tags";
    String CAF_TAGS_ID_PREFIX = "caf-tags:";
    String CAF_PLACEHOLDER_IMAGE_FOLDER_THUMBNAILS = "/content/dam/global/thumbnails/placeholders/folder_thumbnail_placeholder.png";
    String CAF_WORKFLOW_VARIABLE_METADATA_UPDATED = "metadataUpdated";
    String CAF_WORKFLOW_VARIABLE_PROPAGATION_CAF_TAGS = "caf-propagate-caf-tags";
    String CAF_WORKFLOW_VARIABLE_PROPAGATION_WATERMARKING_PROFILE = "caf-propagate-watermarking-profile";
    String CAF_WORKFLOW_VARIABLE_DO_XMP = "doXmp";
    String SSO_USERS_INTERMEDIATE_PATH = "nbcu-sso";
    String PARKS_USERS_INTERMEDIATE_PATH = "nbcu-parks";
    String PSM_USERS_INTERMEDIATE_PATH = "nbcu-psm";
    String AUTHOR_USER_SYNC_TEMP_INTERMEDIATE_PATH = "nbcu-user-sync-temp";
    String PARKS_PARENT_PATH = "/content/dam/caf/en/parks";
    String PSM_PARENT_PATH = "/content/dam/caf/en/presentation-and-sales-materials";
    String SQL2 = "SQL2";
    String ALLOWED_PATHS = NameConstants.PN_ALLOWED_PATHS;
    String EXCLUDED_PATHS = "excludedPaths";
    String QUERY_EXECUTION_MS = "query-execution-ms";
    String SAML_REQUEST_PATH = "saml_request_path";
    String IP_FAMILY_TAGNAME = "ip-family";
    String PROPERTY_TAGNAME = "property";
    String ASSET_TYPE_TAGNAME = "asset-type";
    String INHERITED = "inherited";

    String CONTENT_ROOT = "/content/asset-share-commons";
    String CONTENT_ROOT_ULH = "/content/nbcu-pe-licensees";
    String TAGS_NODE_RELPATH = "root/rail/responsivegrid";
    String TAGS_COMPONENT_RESOURCETYPE = "caf/components/asset-share-commons/search/tags";
    String TAGS_COMPONENT_AUTO_RESOURCETYPE = "caf/components/asset-share-commons/search/tags-autopopulate/tags";
    String PROPERTY_COMPONENT_RESOURCETYPE = "caf/components/asset-share-commons/search/property";

    String RENDITION_SUFFIX = ".renditions/original/asset.rendition";
    String ASSET_DOWNLOADED = DamEvent.Type.DOWNLOADED.toString();
    String CAF_TERMS_ACCEPTED = "CAF-TERMS-ACCEPTED";
    String ADMIN_DEBUG = "admin-debug";
    String ADMINISTRATORS_GROUP_NAME = "administrators";
    String AUDIT = "AUDIT: ";
    String EXTENSION = "extension";
    String MIME_TYPE = "mimetype";
    String APPLICATION_NAME = "applicationName";
    String CONTENT_TYPE = "Content-Type";
    String DELETE_TOTP = "deletetotp";
    String OID = "oid";
    String ENABLE = "enable";
    String TOPIC_DOWNLOADS_WATERMARKING_AUTO_RETRY = "com/caf/core/jobs/downloads/watermarking/auto-retry";
    String USER_SITE_COOKIE_NAME = "nbcu-site";
    String USER_SITE_VALUE_CAF = "caf";
    String USER_SITE_VALUE_ULH = "ulh";
    String USER_COLLECTIONS_COOKIE_NAME = "caf-coll";
    String USER_PREFERENCES_COOKIE_NAME = "caf-pref";
    String USER_COMPONENT_IPFAMILIES_PROPERTIES_ASSETTYPES_MAP = "caf-ip-map";
    String USER_PREFERENCES_SET_NULL_VALUES = "set-null-values";
    String FROM_ADDRESS_ULH = "donotreply-ulh@nbcuni.com";
    String HOSTNAME_URL_PROD_CAF = "https://creativeassets.nbcuni.com";
    String HOSTNAME_URL_PROD_ULH = "https://universallicenseehub.nbcuni.com";

    String SORT_ORDER = "sortOrder";
    String SORT_DIRECTION = "sortDirection";
    String FILENAME_PENDING = "filename pending";

    enum UserType {
        SSO, OAUTH
    }

    enum CAF_Languages {
        EN, DE, ES, ES_LA, FR, IT, JA, KO_KR, PT_BR, ZH_CN, ZH_TW
    }

    enum FEATURE_FLAG {
        VERSION1, VERSION2, VERSION3, VERSION4
    }

    enum AZURE_COLLECTIONS_ACTION {
        CREATE_COLLECTION, DELETE_COLLECTION, ADD_ASSETS, REMOVE_ASSETS
    }

    enum USER_PREFERENCES {
        SHOW_FEATURED_IP, SHOW_FEATURED_IP_LIST, USER_SELECTED_FEATURED_IP,
        SHOW_BROWSE_BY_ASSET_TYPE, SHOW_BROWSE_BY_ASSET_TYPE_LIST, USER_SELECTED_ASSET_TYPES,
        SHOW_FULL_IP_LIST, USER_SELECTED_IP,
        SHOW_ANNOUNCEMENTS, THEME_SELECTION
    }

    enum DOWNLOAD_REQUEST_STATUS {
        REQUESTED, QUEUED, PROCESSING, READY_FOR_ZIP, ZIPPING, COMPLETED, FAILED, ERROR
    }

    enum RENDITION_TYPES {
        PDF_FROM_KEYNOTE_FULL, PDF_FROM_PPTX_FULL, PDF_FROM_PPTX_FIRST_SLIDE, PDF_FROM_KEYNOTE_FIRST_SLIDE, JPEG_FROM_KEYNOTE_FIRST_SLIDE
    }
}