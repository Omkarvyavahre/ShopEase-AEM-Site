package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = OAuthProviderSettingsConfig.class, immediate = true)
@Designate(ocd = OAuthProviderSettingsConfig.Cfg.class, factory = true)
public class OAuthProviderSettingsConfig {

    @ObjectClassDefinition(name = "CAF Azure OAuth2 Provider Configuration", description = "CAF Azure OAuth2 Provider Configuration")
    public @interface Cfg {

        String ID = "ID";
        String ID_DESC = "ID used to identify this config via code";
        String OAUTH_CONFIG_ID_NAME = "OAuth Config ID";
        String OAUTH_CONFIG_ID_DESCRIPTION = "OAuth Config ID";
        String OAUTH_PROVIDER_ID_NAME = "OAuth Provider ID";
        String OAUTH_PROVIDER_ID_DESCRIPTION = "OAuth Provider ID";

        @AttributeDefinition(name = ID, description = ID_DESC, type = AttributeType.STRING)
        String id() default "";

        @AttributeDefinition(name = OAUTH_CONFIG_ID_NAME, description = OAUTH_CONFIG_ID_DESCRIPTION, type = AttributeType.STRING)
        String oauth_config_id() default "";

        @AttributeDefinition(name = OAUTH_PROVIDER_ID_NAME, description = OAUTH_PROVIDER_ID_DESCRIPTION, type = AttributeType.STRING)
        String provider_id() default "";
    }

    private String id;
    private String oauth_config_id;
    private String provider_id;

    @Activate
    protected void activate(final OAuthProviderSettingsConfig.Cfg cfg) {
        this.id = cfg.id();
        this.oauth_config_id = cfg.oauth_config_id();
        this.provider_id = cfg.provider_id();
    }
}