package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = UserPreferencesConfig.class, immediate = true)
@Designate(ocd = UserPreferencesConfig.Cfg.class)
public class UserPreferencesConfig {

    @ObjectClassDefinition(name = "User Preferences config", description = "CAF User Preferences config settings")
    public @interface Cfg {

        String COOKIES_ENABLED_NAME = "Cookies Enabled";
        String COOKIES_ENABLED_DESCRIPTION = "true/false flag for using browser cookies for user preferences. Existing cookies are deleted if disabled. Default is true";

        @AttributeDefinition(name = COOKIES_ENABLED_NAME, description = COOKIES_ENABLED_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean cookies_enabled() default true;
    }

    private boolean cookies_enabled;

    @Activate
    protected void activate(final UserPreferencesConfig.Cfg cfg) {
        this.cookies_enabled = cfg.cookies_enabled();
    }

}