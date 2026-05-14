package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = AdobeDataLayerConfig.class, immediate = true)
@Designate(ocd = AdobeDataLayerConfig.Cfg.class)
public class AdobeDataLayerConfig {

    @ObjectClassDefinition(name = "Analytics Data Layer config", description = "Analytics Data Layer config settings")
    public @interface Cfg {

        String DEBUG_ENABLED_NAME = "Debug Enabled";
        String DEBUG_ENABLED_DESCRIPTION = "Debug true/false flag for console logging for the Adobe Launch data layer.";

        @AttributeDefinition(name = DEBUG_ENABLED_NAME, description = DEBUG_ENABLED_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean debug_enabled() default false;
    }

    private boolean debug_enabled;

    @Activate
    protected void activate(final AdobeDataLayerConfig.Cfg cfg) {
        this.debug_enabled = cfg.debug_enabled();
    }

}