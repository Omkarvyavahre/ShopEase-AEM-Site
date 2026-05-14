package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = CollectionsConfig.class, immediate = true)
@Designate(ocd = CollectionsConfig.Cfg.class)
public class CollectionsConfig {

    @ObjectClassDefinition(name = "User Collections config", description = "CAF User Collections config settings")
    public @interface Cfg {

        String COOKIES_ENABLED_NAME = "Cookies Enabled";
        String COOKIES_ENABLED_DESCRIPTION = "true/false flag for using browser cookies for collections. Existing cookies are deleted if disabled. Default is false";

        @AttributeDefinition(name = COOKIES_ENABLED_NAME, description = COOKIES_ENABLED_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean cookies_enabled() default false;
    }

    private boolean cookies_enabled;

    @Activate
    protected void activate(final CollectionsConfig.Cfg cfg) {
        this.cookies_enabled = cfg.cookies_enabled();
    }

}