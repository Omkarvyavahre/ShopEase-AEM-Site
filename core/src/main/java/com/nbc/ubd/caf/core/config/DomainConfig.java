package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = DomainConfig.class, immediate = true)
@Designate(ocd = DomainConfig.Cfg.class, factory = true)
public class DomainConfig {

    @ObjectClassDefinition(name = "Web Domain Settings", description = "Settings specific to web domain request handling")
    public @interface Cfg {

        String ID = "ID";
        String ID_DESC = "ID used to identify this config via code";
        String DOMAIN_NAME_NAME = "Domain Name";
        String DOMAIN_NAME_DESCRIPTION = "Fully Qualified Domain Name (FQDN) used for the site. Leave empty if using a shared FQDN (e.g., local, author, and non-prod instances)";
        String LOGIN_HTML_PAGE_URI_NAME = "Login Page HTML URI";
        String LOGIN_HTML_PAGE_URI_DESCRIPTION = "Relative URI of the login page. Include .html at the end.";
        String REG_HTML_PAGE_URI_NAME = "Registration Page HTML URI";
        String REG_HTML_PAGE_URI_DESCRIPTION = "Relative URI of the registration page. Include .html at the end.";
        String ULH_CONTENT_ROOT_PATH_NAME = "Root Path";
        String ULH_CONTENT_ROOT_PATH_DESCRIPTION = "Root AEM node path for the site. Do not add trailing slash or .html.";
        String LOGIN_QUERYSTRING_HOOK_NAME = "Login Querystring Hook Param Name";
        String LOGIN_QUERYSTRING_HOOK_DESCRIPTION = "MUST MATCH HARD-CODED DISPATCHER REWRITE RULE. When this parameter is present in the querystring when not logged in, user will be redirected to this config's login page. Useful for testing login from non-prod instances with shared author and publish URLs.";
        String CLIENT_ID = "CLIENT ID";
        String CLIENT_ID_DESC = "Client ID for the login token for the registration submission. Same as the OAuth client id";
        String OAUTH_P_VALUE_NAME = "OAuth P Value";
        String OAUTH_P_VALUE_DESCRIPTION = "P value for this config, used in OAuth authorize redirects. This value originates from the external OAuth provider";
        String USE_CAF_FOR_SSO_NAME = "Use CAF for SSP";
        String USE_CAF_FOR_SSO_DESCRIPTION = "When true, redirect SSO requests through the CAF domain";
        String RECAPTCHA_ENABLE_NAME = "reCAPTCHA API Key";
        String RECAPTCHA_ENABLE_DESCRIPTION = "Server-side reCAPTCHA API Key used to validate tokens from the custom CAF backend reCAPTCHA servlet";
        String RECAPTCHA_HTML_KEY_NAME = "reCAPTCHA HTML Key";
        String RECAPTCHA_HTML_KEY_DESCRIPTION = "Client-side reCAPTCHA HTML Key";
        String RECAPTCHA_API_KEY_NAME = "reCAPTCHA API Key";
        String RECAPTCHA_API_KEY_DESCRIPTION = "Server-side reCAPTCHA API Key used to validate tokens from the custom CAF backend reCAPTCHA servlet";

        @AttributeDefinition(name = ID, description = ID_DESC, type = AttributeType.STRING)
        String id() default "";

        @AttributeDefinition(name = DOMAIN_NAME_NAME, description = DOMAIN_NAME_DESCRIPTION, type = AttributeType.STRING)
        String domain_name() default "";

        @AttributeDefinition(name = ULH_CONTENT_ROOT_PATH_NAME, description = ULH_CONTENT_ROOT_PATH_DESCRIPTION, type = AttributeType.STRING)
        String content_root() default "";

        @AttributeDefinition(name = LOGIN_HTML_PAGE_URI_NAME, description = LOGIN_HTML_PAGE_URI_DESCRIPTION, type = AttributeType.STRING)
        String login_page_uri() default "";

        @AttributeDefinition(name = REG_HTML_PAGE_URI_NAME, description = REG_HTML_PAGE_URI_DESCRIPTION, type = AttributeType.STRING)
        String reg_page_uri() default "";

        @AttributeDefinition(name = LOGIN_QUERYSTRING_HOOK_NAME, description = LOGIN_QUERYSTRING_HOOK_DESCRIPTION, type = AttributeType.STRING)
        String login_querystring_hook() default "";

        @AttributeDefinition(name = CLIENT_ID, description = CLIENT_ID_DESC, type = AttributeType.STRING)
        String oauth_client_id() default "";

        @AttributeDefinition(name = OAUTH_P_VALUE_NAME, description = OAUTH_P_VALUE_DESCRIPTION, type = AttributeType.STRING)
        String oauth_p_value() default "";

        @AttributeDefinition(name = USE_CAF_FOR_SSO_NAME, description = USE_CAF_FOR_SSO_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean use_caf_for_sso() default true;

        @AttributeDefinition(name = RECAPTCHA_ENABLE_NAME, description = RECAPTCHA_ENABLE_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean recaptcha_enable() default false;

        @AttributeDefinition(name = RECAPTCHA_HTML_KEY_NAME, description = RECAPTCHA_HTML_KEY_DESCRIPTION, type = AttributeType.STRING)
        String recaptcha_html_key() default "";

        @AttributeDefinition(name = RECAPTCHA_API_KEY_NAME, description = RECAPTCHA_API_KEY_DESCRIPTION, type = AttributeType.STRING)
        String recaptcha_api_key() default "";
    }

    private String id;
    private String domain_name;
    private String login_page_uri;
    private String reg_page_uri;
    private String content_root;
    private String login_querystring_hook;
    private String oauth_client_id;
    private String oauth_p_value;
    private boolean use_caf_for_sso;
    private boolean recaptcha_enable;
    private String recaptcha_html_key;
    private String recaptcha_api_key;

    @Activate
    protected void activate(final DomainConfig.Cfg cfg) {
        this.id = cfg.id();
        this.domain_name = cfg.domain_name();
        this.login_page_uri = cfg.login_page_uri();
        this.reg_page_uri = cfg.reg_page_uri();
        this.content_root = cfg.content_root();
        this.login_querystring_hook = cfg.login_querystring_hook();
        this.oauth_client_id = cfg.oauth_client_id();
        this.oauth_p_value = cfg.oauth_p_value();
        this.use_caf_for_sso = cfg.use_caf_for_sso();
        this.recaptcha_enable = cfg.recaptcha_enable();
        this.recaptcha_html_key = cfg.recaptcha_html_key();
        this.recaptcha_api_key = cfg.recaptcha_api_key();
    }

}