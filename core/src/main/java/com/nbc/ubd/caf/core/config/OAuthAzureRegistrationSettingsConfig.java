package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = OAuthAzureRegistrationSettingsConfig.class, immediate = true)
@Designate(ocd = OAuthAzureRegistrationSettingsConfig.Cfg.class, factory = true)
public class OAuthAzureRegistrationSettingsConfig {

    @ObjectClassDefinition(name = "CAF Azure OAuth2 User Registration Configuration", description = "CAF Azure OAuth2 User Registration Configuration")
    public @interface Cfg {

        String ID = "ID";
        String ID_DESC = "ID used to identify this config via code";
        String TOKEN_URL_KEY = "TOKEN URL KEY";
        String TOKEN_URL_KEY_DESC = "Key used in token URL path to get a login token for the registration submission";
        String CLIENT_ID = "CLIENT ID";
        String CLIENT_ID_DESC = "Client ID for the login token for the registration submission. Same as the OAuth client id";
        String CLIENT_SECRET = "CLIENT SECRET";
        String CLIENT_SECRET_DESC = "Client Secret for the login token for the registration submission. Same as the OAuth client secret";
        String DEFAULT_GROUP = "DEFAULT GROUP";
        String DEFAULT_GROUP_DESC = "Default group to add users to";
        String JSON_BODY_APPLICATION_NAME = "JSON BODY APPLICATION NAME";
        String JSON_BODY_APPLICATION_NAME_DESC = "applicationName used in the json body of the POST request";
        String REG_URL = "REG URL";
        String REG_URL_DESC = "Absolute URL of the Azure registration service";
        String SUB_KEY = "SUB KEY";
        String SUB_KEY_DESC = "Registration/APIM Subscription Key";
        String MTLS_ENABLED = "mTLS Enabled";
        String MTLS_ENABLED_DESC = "Use a mTLS certificate to get bearer tokens";
        String MTLS_PATH = "mTLS PFX Path";
        String MTLS_PATH_DESC = "JCR path to the mTLS PFX file used in Azure B2C requests";
        String MTLS_P = "mTLS PFX Passphrase";
        String MTLS_P_DESC = "Passphrase of the mTLS certificate used in Azure B2C requests";

        @AttributeDefinition(name = ID, description = ID_DESC, type = AttributeType.STRING)
        String id() default "";

        @AttributeDefinition(name = TOKEN_URL_KEY, description = TOKEN_URL_KEY_DESC, type = AttributeType.STRING)
        String token_url_key() default "";

        @AttributeDefinition(name = CLIENT_ID, description = CLIENT_ID_DESC, type = AttributeType.STRING)
        String client_id() default "";

        @AttributeDefinition(name = CLIENT_SECRET, description = CLIENT_SECRET_DESC, type = AttributeType.STRING)
        String client_secret() default "";

        @AttributeDefinition(name = DEFAULT_GROUP, description = DEFAULT_GROUP_DESC, type = AttributeType.STRING)
        String oauth_default_group() default "";

        @AttributeDefinition(name = REG_URL, description = REG_URL_DESC, type = AttributeType.STRING)
        String reg_url() default "";

        @AttributeDefinition(name = SUB_KEY, description = SUB_KEY_DESC, type = AttributeType.STRING)
        String reg_sub_key() default "";

        @AttributeDefinition(name = JSON_BODY_APPLICATION_NAME, description = JSON_BODY_APPLICATION_NAME_DESC, type = AttributeType.STRING)
        String reg_app_name() default "";

        @AttributeDefinition(name = MTLS_ENABLED, description = MTLS_ENABLED_DESC, type = AttributeType.BOOLEAN)
        boolean mtls_enabled() default false;

        @AttributeDefinition(name = MTLS_PATH, description = MTLS_PATH_DESC, type = AttributeType.STRING)
        String mtls_cert_path() default "";

        @AttributeDefinition(name = MTLS_P, description = MTLS_P_DESC, type = AttributeType.STRING)
        String mtls_p() default "";

    }

    private String id;
    private String token_url_key;
    private String client_id;
    private String client_secret;
    private String oauth_default_group;
    private String reg_url;
    private String reg_sub_key;
    private String reg_app_name;
    private boolean mtls_enabled;
    private String mtls_cert_path;
    private String mtls_p;

    @Activate
    protected void activate(final OAuthAzureRegistrationSettingsConfig.Cfg cfg) {
        this.id = cfg.id();
        this.token_url_key = cfg.token_url_key();
        this.client_id = cfg.client_id();
        this.client_secret = cfg.client_secret();
        this.oauth_default_group = cfg.oauth_default_group();
        this.reg_url = cfg.reg_url();
        this.reg_sub_key = cfg.reg_sub_key();
        this.reg_app_name = cfg.reg_app_name();
        this.mtls_enabled = cfg.mtls_enabled();
        this.mtls_cert_path = cfg.mtls_cert_path();
        this.mtls_p = cfg.mtls_p();
    }

}