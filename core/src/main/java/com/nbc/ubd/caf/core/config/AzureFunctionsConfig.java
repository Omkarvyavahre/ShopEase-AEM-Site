package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = AzureFunctionsConfig.class, immediate = true)
@Designate(ocd = AzureFunctionsConfig.Cfg.class)
public class AzureFunctionsConfig {

    @ObjectClassDefinition(name = "CAF Azure Functions Settings", description = "CAF Azure Functions Settings")
    public @interface Cfg {

        String AZURE_KEY_NAME = "Azure Key";
        String AZURE_KEY_DESCRIPTION = "Azure Function Key / Code";
        String AZURE_BASE_URL_NAME = "Azure Base URL";
        String AZURE_BASE_URL_DESCRIPTION = "Azure base URL without trailing /";
        String AZURE_NLP_ENABLED_NAME = "Azure Functions NLP Enabled";
        String AZURE_NLP_ENABLED_DESCRIPTION = "Azure Functions NLP Enabled toggle";
        String AZURE_NLP_URI_NAME = "Azure Functions NLP URI";
        String AZURE_NLP_URI_DESCRIPTION = "Azure Functions NLP URI without trailing /";
        String AZURE_OPENAI_BASE_URL_NAME = "Azure OPENAI Base URL";
        String AZURE_OPENAI_BASE_URL_DESCRIPTION = "Azure OPENAI base URL without trailing /";
        String AZURE_OPENAI_KEY_NAME = "Azure OPENAI Key";
        String AZURE_OPENAI_KEY_DESCRIPTION = "Azure OPENAI secret key";
        String AZURE_OPENAI_DEPLOYMENT_NAME = "Azure OPENAI Deployment";
        String AZURE_OPENAI_DEPLOYMENT_DESCRIPTION = "Azure OPENAI deployment name";
        String AZURE_OPENAI_VERSION_NAME = "Azure OPENAI Version";
        String AZURE_OPENAI_VERSION_DESCRIPTION = "Azure OPENAI version string";
        String AZURE_OPENAI_NLP_PROMPT_FRAGMENT_NAME = "Prompt Content Fragment Path";
        String AZURE_OPENAI_NLP_PROMPT_FRAGMENT_DESCRIPTION = "AEM path to the content fragment containing the Azure OpenAI prompt for Natural Language search";
        String AZURE_REQUEST_DOWNLOAD_URI_NAME = "Azure Request Download URI";
        String AZURE_REQUEST_DOWNLOAD_URI_DESCRIPTION = "Azure Download Function relative URI";
        String AZURE_REQUEST_DOWNLOAD_REPROCESSING_URI_NAME = "Azure Reprocess Downloads URI";
        String AZURE_REQUEST_DOWNLOAD_REPROCESSING_URI_DESCRIPTION = "Azure reprocess downloads relative URI";
        String AZURE_UPDATE_DOWNLOAD_ID_NAME = "Azure Update Id URI";
        String AZURE_UPDATE_DOWNLOAD_ID_DESCRIPTION = "Azure Function relative URI for updating aem ids";
        String AZURE_UPDATE_FONTS_NAME = "Azure Update Fonts URI";
        String AZURE_UPDATE_FONTS_DESCRIPTION = "Azure Function relative URI for updating fonts";
        String AZURE_REQUEST_RENDITIONS_URI_NAME = "Azure Request Renditions URI";
        String AZURE_REQUEST_RENDITIONS_URI_DESCRIPTION = "Azure Renditions Function relative URI";
        String AZURE_UPLOAD_ASSETS_METADATA_ENABLED_NAME = "Azure Upload CAF Assets Enable Toggle";
        String AZURE_UPLOAD_ASSETS_METADATA_ENABLED_DESCRIPTION = "Turn on/off the Azure Upload CAF Assets Metadata job";
        String AZURE_UPLOAD_ASSETS_METADATA_URI_NAME = "Azure Upload CAF Assets Metadata URI";
        String AZURE_UPLOAD_ASSETS_METADATA_URI_DESCRIPTION = "Azure Upload CAF Assets Metadata relative URI";
        String AZURE_UPLOAD_ASSETS_METADATA_MINUTES_NAME = "Azure Upload CAF Assets Metadata Minutes";
        String AZURE_UPLOAD_ASSETS_METADATA_MINUTES_DESCRIPTION = "Number of minutes between scheduled jobs to upload Assets Metadata to Azure";
        String AZURE_UPLOAD_TAGS_URI_NAME = "Azure Upload CAF Tags URI";
        String AZURE_UPLOAD_TAGS_URI_DESCRIPTION = "Azure Upload CAF Tags relative URI";
        String AZURE_UPLOAD_UG_ENABLED_NAME = "Azure Upload CAF UG Enable Toggle";
        String AZURE_UPLOAD_UG_ENABLED_DESCRIPTION = "Turn on/off the Azure Upload CAF UG job";
        String AZURE_UPLOAD_UG_URI_NAME = "Azure Upload CAF UG URI";
        String AZURE_UPLOAD_UG_URI_DESCRIPTION = "Azure Upload CAF UG relative URI";
        String AZURE_UPLOAD_UG_MINUTES_NAME = "Azure Upload CAF UG Minutes";
        String AZURE_UPLOAD_UG_MINUTES_DESCRIPTION = "Number of minutes between scheduled jobs to upload UG to Azure";
        String AZURE_UPLOAD_RSGDATA_URI_NAME = "Azure Upload RSG Data URI";
        String AZURE_UPLOAD_RSGDATA_URI_DESCRIPTION = "Azure Upload RSG Data relative URI";
        String AZURE_UPLOAD_RSGDATA_MANIFEST_URI_NAME = "Azure Upload RSG Data Manifest URI";
        String AZURE_UPLOAD_RSGDATA_MANIFEST_URI_DESCRIPTION = "Azure Upload RSG Data Manifest relative URI";
        String AZURE_RSG_ACTIVE_CONTRACTS_URI_NAME = "Azure RSG Active Contracts URI";
        String AZURE_RSG_ACTIVE_CONTRACTS_URI_DESCRIPTION = "Azure RSG Active Contracts relative URI";

        String DO_COLLECTION_MIGRATIONS_NAME = "Azure Do Collection Migrations";
        String DO_COLLECTION_MIGRATIONS_DESCRIPTION = "Migrate user collections from AEM nodes to Azure when user first gets their AEM collections. Deletes collections from AEM after migrating.";

        @AttributeDefinition(name = AZURE_KEY_NAME, description = AZURE_KEY_DESCRIPTION, type = AttributeType.STRING)
        String azure_key() default "";

        @AttributeDefinition(name = AZURE_BASE_URL_NAME, description = AZURE_BASE_URL_DESCRIPTION, type = AttributeType.STRING)
        String azure_base_url() default "";

        @AttributeDefinition(name = AZURE_NLP_ENABLED_NAME, description = AZURE_NLP_ENABLED_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean azure_nlp_enabled() default true;

        @AttributeDefinition(name = AZURE_NLP_URI_NAME, description = AZURE_NLP_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_nlp_uri() default "";

        @AttributeDefinition(name = AZURE_OPENAI_BASE_URL_NAME, description = AZURE_OPENAI_BASE_URL_DESCRIPTION, type = AttributeType.STRING)
        String azure_openai_base_url() default "";

        @AttributeDefinition(name = AZURE_OPENAI_KEY_NAME, description = AZURE_OPENAI_KEY_DESCRIPTION, type = AttributeType.STRING)
        String azure_openai_key() default "";

        @AttributeDefinition(name = AZURE_OPENAI_DEPLOYMENT_NAME, description = AZURE_OPENAI_DEPLOYMENT_DESCRIPTION, type = AttributeType.STRING)
        String azure_openai_deployment() default "";

        @AttributeDefinition(name = AZURE_OPENAI_VERSION_NAME, description = AZURE_OPENAI_VERSION_DESCRIPTION, type = AttributeType.STRING)
        String azure_openai_version() default "";

        @AttributeDefinition(name = AZURE_OPENAI_NLP_PROMPT_FRAGMENT_NAME, description = AZURE_OPENAI_NLP_PROMPT_FRAGMENT_DESCRIPTION, type = AttributeType.STRING)
        String azure_openai_nlp_prompt_fragment() default "";

        @AttributeDefinition(name = AZURE_REQUEST_DOWNLOAD_URI_NAME, description = AZURE_REQUEST_DOWNLOAD_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_request_download_uri() default "";

        @AttributeDefinition(name = AZURE_REQUEST_DOWNLOAD_REPROCESSING_URI_NAME, description = AZURE_REQUEST_DOWNLOAD_REPROCESSING_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_request_download_reprocessing_uri() default "";

        @AttributeDefinition(name = AZURE_UPDATE_DOWNLOAD_ID_NAME, description = AZURE_UPDATE_DOWNLOAD_ID_DESCRIPTION, type = AttributeType.STRING)
        String azure_update_download_id_uri() default "";

        @AttributeDefinition(name = AZURE_UPDATE_FONTS_NAME, description = AZURE_UPDATE_FONTS_DESCRIPTION, type = AttributeType.STRING)
        String azure_update_fonts_uri() default "";

        @AttributeDefinition(name = AZURE_REQUEST_RENDITIONS_URI_NAME, description = AZURE_REQUEST_RENDITIONS_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_request_renditions_uri() default "";

        @AttributeDefinition(name = AZURE_UPLOAD_ASSETS_METADATA_ENABLED_NAME, description = AZURE_UPLOAD_ASSETS_METADATA_ENABLED_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean azure_upload_assets_metadata_enabled() default false;

        @AttributeDefinition(name = AZURE_UPLOAD_ASSETS_METADATA_URI_NAME, description = AZURE_UPLOAD_ASSETS_METADATA_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_upload_assets_metadata_uri() default "";

        @AttributeDefinition(name = AZURE_UPLOAD_ASSETS_METADATA_MINUTES_NAME, description = AZURE_UPLOAD_ASSETS_METADATA_MINUTES_DESCRIPTION, type = AttributeType.INTEGER)
        int azure_upload_assets_metadata_minutes() default 240;

        @AttributeDefinition(name = AZURE_UPLOAD_TAGS_URI_NAME, description = AZURE_UPLOAD_TAGS_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_upload_tags_uri() default "";

        @AttributeDefinition(name = AZURE_UPLOAD_UG_ENABLED_NAME, description = AZURE_UPLOAD_UG_ENABLED_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean azure_upload_ug_enabled() default false;

        @AttributeDefinition(name = AZURE_UPLOAD_UG_URI_NAME, description = AZURE_UPLOAD_UG_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_upload_ug_uri() default "";

        @AttributeDefinition(name = AZURE_UPLOAD_UG_MINUTES_NAME, description = AZURE_UPLOAD_UG_MINUTES_DESCRIPTION, type = AttributeType.INTEGER)
        int azure_upload_ug_minutes() default 15;

        @AttributeDefinition(name = AZURE_UPLOAD_RSGDATA_URI_NAME, description = AZURE_UPLOAD_RSGDATA_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_upload_rsgdata_uri() default "";

        @AttributeDefinition(name = AZURE_UPLOAD_RSGDATA_MANIFEST_URI_DESCRIPTION, description = AZURE_UPLOAD_RSGDATA_MANIFEST_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_upload_rsgdata_manifest_uri() default "";

        @AttributeDefinition(name = AZURE_RSG_ACTIVE_CONTRACTS_URI_NAME, description = AZURE_RSG_ACTIVE_CONTRACTS_URI_DESCRIPTION, type = AttributeType.STRING)
        String azure_rsg_active_contracts_uri() default "";

        @AttributeDefinition(name = DO_COLLECTION_MIGRATIONS_NAME, description = DO_COLLECTION_MIGRATIONS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean do_collection_migrations() default true;
    }

    private String azure_key;
    private String azure_base_url;
    private boolean azure_nlp_enabled;
    private String azure_nlp_uri;
    private String azure_openai_base_url;
    private String azure_openai_key;
    private String azure_openai_deployment;
    private String azure_openai_version;
    private String azure_openai_nlp_prompt_fragment;
    private String azure_request_download_uri;
    private String azure_request_download_reprocessing_uri;
    private String azure_update_download_id_uri;
    private String azure_update_fonts_uri;
    private String azure_request_renditions_uri;
    private boolean azure_upload_assets_metadata_enabled;
    private String azure_upload_assets_metadata_uri;
    private int azure_upload_assets_metadata_minutes;
    private String azure_upload_tags_uri;
    private boolean azure_upload_ug_enabled;
    private String azure_upload_ug_uri;
    private int azure_upload_ug_minutes;
    private String azure_upload_rsgdata_uri;
    private String azure_upload_rsgdata_manifest_uri;
    private String azure_rsg_active_contracts_uri;
    private boolean do_collections_migrations;

    @Activate
    protected void activate(final AzureFunctionsConfig.Cfg cfg) {
        this.azure_key = cfg.azure_key();
        this.azure_base_url = cfg.azure_base_url();
        this.azure_nlp_enabled = cfg.azure_nlp_enabled();
        this.azure_nlp_uri = cfg.azure_nlp_uri();
        this.azure_openai_base_url = cfg.azure_openai_base_url();
        this.azure_openai_key = cfg.azure_openai_key();
        this.azure_openai_deployment = cfg.azure_openai_deployment();
        this.azure_openai_version = cfg.azure_openai_version();
        this.azure_openai_nlp_prompt_fragment = cfg.azure_openai_nlp_prompt_fragment();
        this.azure_request_download_uri = cfg.azure_request_download_uri();
        this.azure_request_download_reprocessing_uri = cfg.azure_request_download_reprocessing_uri();
        this.azure_update_download_id_uri = cfg.azure_update_download_id_uri();
        this.azure_update_fonts_uri = cfg.azure_update_fonts_uri();
        this.azure_request_renditions_uri = cfg.azure_request_renditions_uri();
        this.azure_upload_assets_metadata_enabled = cfg.azure_upload_assets_metadata_enabled();
        this.azure_upload_assets_metadata_uri = cfg.azure_upload_assets_metadata_uri();
        this.azure_upload_assets_metadata_minutes = cfg.azure_upload_assets_metadata_minutes();
        this.azure_upload_tags_uri = cfg.azure_upload_tags_uri();
        this.azure_upload_ug_enabled = cfg.azure_upload_ug_enabled();
        this.azure_upload_ug_uri = cfg.azure_upload_ug_uri();
        this.azure_upload_ug_minutes = cfg.azure_upload_ug_minutes();
        this.azure_upload_rsgdata_uri = cfg.azure_upload_rsgdata_uri();
        this.azure_upload_rsgdata_manifest_uri = cfg.azure_upload_rsgdata_manifest_uri();
        this.azure_rsg_active_contracts_uri = cfg.azure_rsg_active_contracts_uri();
        this.do_collections_migrations = cfg.do_collection_migrations();
    }

}