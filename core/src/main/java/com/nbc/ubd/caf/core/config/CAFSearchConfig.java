package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = CAFSearchConfig.class, immediate = true)
@Designate(ocd = CAFSearchConfig.Cfg.class)
public class CAFSearchConfig {

    @ObjectClassDefinition(name = "CAF Registration Form Submission Settings", description = "CAF Registration Form Submission Settings")
    public @interface Cfg {

        String FACETS_ENABLED = "true/false to determine if facets are fully disabled or enabled with threshold";
        String ADD_DEFAULT_ASC_EXCLUDED_PATHS = "Default jcr_content and rep:policy path exclusions";
        String EMBARGO_ENABLED = "If enabled, filter query by embargo dates";
        String EMBARGO_POD_ENABLED = "If enabled, filter query by embargo dates";
        String ROLL_UP_ALLOWED_AND_EXCLUDED_FOLDERS = "If true, roll up any found allowed and excluded folder paths to the highest level set of common parent paths. Default is false.";
        String EMPTY_CUG_CHECK = "If true, add empty rep:principalNames check to etAllowedPaths query. Default true.";
        String FILTER_BY_RSG_IDS = "If true, use RSG metadata on property assets to filter, vs fully using paths. Default is true.";
        String DO_QUERY_EXCLUDED_PATHS = "Find and leverage all paths user explicitly does not have access to within parent folders they do have access to, and add to query/profile node.";
        String DO_QUERY_CACHE = "If true, save paths and rsg ids to user's profile node as a cache.";
        String QUERY_CACHE_DURATION = "Number of minutes to cache the user's paths and RSG Ids query in their profile node.";
        String IGNORE_SEARCH_PATHS = "Ignore querystring search paths, if no other params are present in the querystring.";
        String DO_DOWNLOAD_ACCESS_CHECK_ON_RESULTS_NAME = "Check Each Result for Download Access";
        String DO_DOWNLOAD_ACCESS_CHECK_ON_RESULTS_DESCRIPTION = "Default is false. If enabled, each hit will be checked for download access. Expensive from a performance perspective.";
        String DO_WATERMARK_CHECK_ON_RESULTS_NAME = "Check Each Result for Watermark Status";
        String DO_WATERMARK_CHECK_ON_RESULTS_DESCRIPTION = "Default is true. If enabled, each hit will be checked for watermark requirements. Expensive from a performance perspective.";
        String DO_EXTERNAL_USER_QUERIES_NAME = "Run separate queries for external users";
        String DO_EXTERNAL_USER_QUERIES_DESCRIPTION = "Default is false. If enabled, external users will use more rich queries based on what they have access to.";

        @AttributeDefinition(name = FACETS_ENABLED, description = FACETS_ENABLED, type = AttributeType.BOOLEAN)
        boolean facets_enabled() default true;

        @AttributeDefinition(name = ADD_DEFAULT_ASC_EXCLUDED_PATHS, description = ADD_DEFAULT_ASC_EXCLUDED_PATHS, type = AttributeType.BOOLEAN)
        boolean add_default_asc_excluded_paths() default true;

        @AttributeDefinition(name = EMBARGO_ENABLED, description = EMBARGO_ENABLED, type = AttributeType.BOOLEAN)
        boolean embargo_enabed() default false;

        @AttributeDefinition(name = EMBARGO_POD_ENABLED, description = EMBARGO_POD_ENABLED, type = AttributeType.BOOLEAN)
        boolean embargo_pod_enabled() default false;

        @AttributeDefinition(name = ROLL_UP_ALLOWED_AND_EXCLUDED_FOLDERS, description = ROLL_UP_ALLOWED_AND_EXCLUDED_FOLDERS, type = AttributeType.BOOLEAN)
        boolean do_allowed_and_excluded_path_rollups() default false;

        @AttributeDefinition(name = EMPTY_CUG_CHECK, description = EMPTY_CUG_CHECK, type = AttributeType.BOOLEAN)
        boolean do_empty_cug_check() default true;

        @AttributeDefinition(name = FILTER_BY_RSG_IDS, description = FILTER_BY_RSG_IDS, type = AttributeType.BOOLEAN)
        boolean filter_by_rsg_ids() default true;

        @AttributeDefinition(name = DO_QUERY_EXCLUDED_PATHS, description = DO_QUERY_EXCLUDED_PATHS, type = AttributeType.BOOLEAN)
        boolean do_query_path_exclusions() default false;

        @AttributeDefinition(name = DO_QUERY_CACHE, description = DO_QUERY_CACHE, type = AttributeType.BOOLEAN)
        boolean do_query_cache() default true;

        @AttributeDefinition(name = QUERY_CACHE_DURATION, description = QUERY_CACHE_DURATION, type = AttributeType.INTEGER)
        int search_query_cache_duration_minutes() default 1;

        @AttributeDefinition(name = IGNORE_SEARCH_PATHS, description = IGNORE_SEARCH_PATHS, type = AttributeType.BOOLEAN)
        boolean ignore_querystring_paths() default true;

        @AttributeDefinition(name = DO_DOWNLOAD_ACCESS_CHECK_ON_RESULTS_NAME, description = DO_DOWNLOAD_ACCESS_CHECK_ON_RESULTS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean do_download_access_check() default false;

        @AttributeDefinition(name = DO_WATERMARK_CHECK_ON_RESULTS_NAME, description = DO_WATERMARK_CHECK_ON_RESULTS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean do_watermark_check() default true;

        @AttributeDefinition(name = DO_EXTERNAL_USER_QUERIES_NAME, description = DO_EXTERNAL_USER_QUERIES_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean do_external_user_queries() default false;
    }

    private boolean facets_enabled;
    private boolean add_default_asc_excluded_paths;
    private boolean embargo_enabled;
    private boolean embargo_pod_enabled;
    private boolean do_allowed_and_excluded_path_rollups;
    private boolean do_empty_cug_check;
    private boolean filter_by_rsg_ids;
    private boolean do_query_excluded_paths;
    private boolean do_query_cache;
    private int search_query_cache_duration_minutes;
    private boolean ignoreSearchPaths;
    private boolean do_download_access_check;
    private boolean do_watermark_check;
    private boolean do_external_user_queries;

    @Activate
    protected void activate(final CAFSearchConfig.Cfg cfg) {
        this.facets_enabled = cfg.facets_enabled();
        this.add_default_asc_excluded_paths = cfg.add_default_asc_excluded_paths();
        this.embargo_enabled = cfg.embargo_enabed();
        this.embargo_pod_enabled = cfg.embargo_pod_enabled();
        this.do_allowed_and_excluded_path_rollups = cfg.do_allowed_and_excluded_path_rollups();
        this.do_empty_cug_check = cfg.do_empty_cug_check();
        this.filter_by_rsg_ids = cfg.filter_by_rsg_ids();
        this.do_query_excluded_paths = cfg.do_query_path_exclusions();
        this.do_query_cache = cfg.do_query_cache();
        this.search_query_cache_duration_minutes = cfg.search_query_cache_duration_minutes();
        this.ignoreSearchPaths = cfg.ignore_querystring_paths();
        this.do_download_access_check = cfg.do_download_access_check();
        this.do_watermark_check = cfg.do_watermark_check();
        this.do_external_user_queries = cfg.do_external_user_queries();
    }

}